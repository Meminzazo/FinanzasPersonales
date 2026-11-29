package com.finanzaspersonales.data.backup
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.documentfile.provider.DocumentFile
import com.finanzaspersonales.domain.repository.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
private val Context.backupPreferences by preferencesDataStore("backup_status")
class BackupManager @Inject constructor(@ApplicationContext private val context:Context,private val repository:FinanceRepository):BackupRepository {
 private val vault=BackupPasswordVault();private val mutex=Mutex()
 private object Keys {val folder=stringPreferencesKey("folder");val name=stringPreferencesKey("folder_name");val password=stringPreferencesKey("password");val mode=stringPreferencesKey("mode");val retention=intPreferencesKey("retention");val retentionEnabled=booleanPreferencesKey("retention_enabled");val last=stringPreferencesKey("last_backup");val file=stringPreferencesKey("last_file");val error=stringPreferencesKey("error")}
 override val state=context.backupPreferences.data.map {p->BackupState(folderUri=p[Keys.folder],folderName=p[Keys.name],mode=runCatching {AutomaticBackupMode.valueOf(p[Keys.mode] ?: "OFF")}.getOrDefault(AutomaticBackupMode.OFF),retention=p[Keys.retention] ?: 10,retentionEnabled=p[Keys.retentionEnabled] ?: false,lastBackup=p[Keys.last] ?: "Todavía no has creado un respaldo",lastFile=p[Keys.file],error=p[Keys.error])}
 private fun now()=LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
 override suspend fun configureFolder(uri:String,name:String,password:CharArray)=mutex.withLock {
  try {
   val parsed=Uri.parse(uri);context.contentResolver.takePersistableUriPermission(parsed,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
   val directory=DocumentFile.fromTreeUri(context,parsed);require(directory?.isDirectory==true && directory.canWrite()) {"No se puede escribir en esa carpeta."}
   val encrypted=vault.encrypt(password)
   context.backupPreferences.edit {it[Keys.folder]=uri;it[Keys.name]=name;if(encrypted.isNotBlank())it[Keys.password]=encrypted;it[Keys.error]=""};Unit
  } finally {password.fill('\u0000')}
 }
 override suspend fun disconnectFolder()=mutex.withLock {
  val current=state.first().folderUri
  current?.let {runCatching {context.contentResolver.releasePersistableUriPermission(Uri.parse(it),Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)}}
  vault.clear();context.backupPreferences.edit {it.remove(Keys.folder);it.remove(Keys.name);it.remove(Keys.password);it[Keys.mode]=AutomaticBackupMode.OFF.name;it[Keys.error]=""};Unit
 }
 override suspend fun setMode(mode:AutomaticBackupMode) {val s=state.first();require(mode==AutomaticBackupMode.OFF || s.configured) {"Primero elige una carpeta."};context.backupPreferences.edit {it[Keys.mode]=mode.name}}
 override suspend fun setRetention(count:Int) {require(count in 1..100) {"Conserva entre 1 y 100 copias."};context.backupPreferences.edit {it[Keys.retention]=count;it[Keys.retentionEnabled]=true}}
 override suspend fun backupToFolder()=mutex.withLock {withContext(Dispatchers.IO) {
  val s=state.first();val uri=s.folderUri ?: error("Primero elige una carpeta de respaldos.");val passwordValue=context.backupPreferences.data.first()[Keys.password] ?: error("Vuelve a configurar la contraseña del respaldo.")
  val directory=DocumentFile.fromTreeUri(context,Uri.parse(uri));require(directory?.isDirectory==true && directory.canWrite()) {"La carpeta ya no está disponible. Vuelve a elegirla."}
  val password=vault.decrypt(passwordValue);var created:DocumentFile?=null
  try {
   val bytes=BackupCodec.encrypt(BackupCodec.encode(repository.snapshot()),password);require(bytes.size<=20_000_000) {"El respaldo excede el límite de 20 MB."}
   val filename="finanzas-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))}-${java.util.UUID.randomUUID().toString().take(8)}.fpb"
   created=directory.createFile("application/octet-stream",filename) ?: error("No se pudo crear el archivo en la carpeta.")
   context.contentResolver.openOutputStream(created.uri,"wt")?.use {it.write(bytes);it.flush()} ?: error("No se pudo abrir el destino.")
   val owned=directory.listFiles().filter {it.isFile && Regex("^finanzas-\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}-[0-9a-f]{8}\\.fpb$").matches(it.name ?: "")}.sortedByDescending {it.name}
   if(s.retentionEnabled) owned.drop(s.retention).forEach {runCatching {it.delete()}}
   context.backupPreferences.edit {it[Keys.last]=now();it[Keys.file]=filename;it[Keys.error]=""}
  } catch(e:Exception) {created?.delete();context.backupPreferences.edit {it[Keys.error]=e.message ?: "No se pudo crear el respaldo."};throw e} finally {password.fill('\u0000')};Unit
 }}
 override suspend fun export(destination:String,password:CharArray)=mutex.withLock {withContext(Dispatchers.IO) {
  try {val bytes=BackupCodec.encrypt(BackupCodec.encode(repository.snapshot()),password);require(bytes.size<=20_000_000);context.contentResolver.openOutputStream(Uri.parse(destination),"wt")?.use {it.write(bytes);it.flush()} ?: error("No se pudo abrir el destino.");context.backupPreferences.edit {it[Keys.last]=now()};Unit} finally {password.fill('\u0000')}
 }}
 override suspend fun restore(source:String,password:CharArray)=mutex.withLock {withContext(Dispatchers.IO) {
  try {val encrypted=context.contentResolver.openInputStream(Uri.parse(source))?.use {input->val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192);while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=20_000_000) {"El archivo es demasiado grande."};out.write(buffer,0,n)};out.toByteArray()} ?: error("No se pudo leer el archivo.");val restored=BackupCodec.decode(BackupCodec.decrypt(encrypted,password));val safety=BackupCodec.encrypt(BackupCodec.encode(repository.snapshot()),password);val target=File(context.filesDir,"before-restore.fpb");val temp=File(context.filesDir,"before-restore.tmp");temp.outputStream().use {it.write(safety);it.fd.sync()};if(target.exists())target.delete();check(temp.renameTo(target));repository.restore(restored)} finally {password.fill('\u0000')}
 }}
 override suspend fun exportSafety(destination:String)=withContext(Dispatchers.IO) {val file=File(context.filesDir,"before-restore.fpb");require(file.exists());context.contentResolver.openOutputStream(Uri.parse(destination),"wt")?.use {output->file.inputStream().use {it.copyTo(output)}} ?: error("No se pudo abrir el destino.");Unit}
}
