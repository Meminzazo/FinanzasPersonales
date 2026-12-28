package com.finanzaspersonales.presentation
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finanzaspersonales.domain.model.*
import com.finanzaspersonales.domain.repository.*
import com.finanzaspersonales.domain.usecase.ConfirmSchedule
import com.finanzaspersonales.data.backup.BackupScheduler
import android.net.Uri
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
@HiltViewModel class FinanceViewModel @Inject constructor(private val repo:FinanceRepository,private val confirmSchedule:ConfirmSchedule,private val backups:BackupRepository,private val backupScheduler:BackupScheduler,
 private val reminders:com.finanzaspersonales.data.reminders.ReminderScheduler):ViewModel() {
 val reminderSettings=reminders.settings.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),null)
 val notifications get()=reminders.notifications

 fun refreshReminders(change:ReminderSettings?=null,reschedule:Boolean=true) {
  viewModelScope.launch {
   try { reminders.refresh(change,reschedule) }
   catch(e:CancellationException) { throw e }
   catch(e:Exception) { messages.emit("No se pudieron actualizar los recordatorios. Revisa Más → Notificaciones.") }
  }
 }
 private fun changePayments(success:String,block:suspend()->Unit)=run(success) {
  block()
  refreshReminders(reschedule=false)
 }
 fun testReminder()=run("Notificación de prueba enviada") { notifications.test() }
 val ledger=repo.ledger.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),Ledger())
 val backupState=backups.state.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),BackupState())
 val busy=MutableStateFlow(false);val ready=MutableStateFlow(false)
 private val messages=MutableSharedFlow<String>(extraBufferCapacity=10);val message=messages.asSharedFlow();private val operations=Mutex();private var pending=0
 init {run {repo.seed();val mode=backups.state.first().mode;backupScheduler.configure(mode);backupScheduler.onAppOpen(mode);ready.value=true}}
 fun run(success:String?=null,block:suspend()->Unit){pending++;busy.value=true;viewModelScope.launch {try{operations.withLock {block()};success?.let {messages.emit(it)}}catch(e:CancellationException){throw e}catch(e:Exception){messages.emit(if(e is javax.crypto.AEADBadTagException)"Contraseña incorrecta o archivo dañado." else e.message ?: "No se pudo completar la operación.")}finally{pending--;busy.value=pending>0}}}
 fun movement(m:Movement)=run("Movimiento guardado"){repo.movement(m)};fun delete(m:Movement)=run("Movimiento eliminado"){repo.deleteMovement(m.id)}
 fun category(c:Category)=changePayments("Categoría guardada"){repo.category(c)};fun schedule(s:Schedule)=changePayments("Programación guardada"){repo.schedule(s)};fun delete(s:Schedule)=changePayments("Programación eliminada"){repo.deleteSchedule(s.id)}
 fun confirm(s:Schedule,cents:Long,date:LocalDate)=changePayments("Movimiento confirmado"){confirmSchedule(s.id,s.due,cents,date)};fun goal(g:Goal)=run("Meta guardada"){repo.goal(g)};fun saving(s:Saving)=run("Ahorro actualizado"){repo.saving(s)}
 fun createPlan(p:InstallmentPlan)=changePayments("Compra MSI registrada"){repo.createPlan(p)};fun updatePlan(p:InstallmentPlan)=changePayments("Compra MSI actualizada; pagos conservados"){repo.updatePlan(p)};fun deletePlan(p:InstallmentPlan)=changePayments("Compra MSI eliminada"){repo.deletePlan(p.id)};fun installment(p:InstallmentPlan,n:Int,date:LocalDate)=changePayments("Mensualidad pagada"){repo.confirmInstallment(p.id,n,date)}
 fun account(a:CreditAccount)=run("Tarjeta o deuda guardada"){repo.account(a)};fun payment(p:DebtPayment)=changePayments("Pago registrado"){repo.payment(p)};fun delete(p:DebtPayment)=changePayments("Pago eliminado"){repo.deletePayment(p.id)}
 fun configureBackupFolder(uri:Uri,name:String,password:CharArray)=run("Carpeta de respaldos configurada"){backups.configureFolder(uri.toString(),name,password)}
 fun backupNow()=run("Archivo entregado al proveedor. Si elegiste Drive, la sincronización puede continuar."){backups.backupToFolder()}
 fun backupMode(mode:AutomaticBackupMode)=run {backups.setMode(mode);backupScheduler.configure(mode);backupScheduler.onAppOpen(mode)}
 fun retention(count:Int)=run("Se conservarán las últimas $count copias"){backups.setRetention(count)}
 fun disconnectBackup()=run("Carpeta desconectada; los archivos existentes no se eliminaron"){backups.disconnectFolder();backupScheduler.configure(AutomaticBackupMode.OFF)}
 fun export(uri:Uri,p:CharArray)=run("Archivo guardado. Si elegiste Drive, comprueba allí que termine de subirse."){backups.export(uri.toString(),p)}
 fun restore(uri:Uri,p:CharArray)=changePayments("Respaldo restaurado. Se conservó una copia previa protegida con esta contraseña."){backups.restore(uri.toString(),p)}
 fun safety(uri:Uri)=run("Copia previa exportada"){backups.exportSafety(uri.toString())}
}
