package com.finanzaspersonales.data.backup

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class BackupPasswordVault {
 private val alias="finanzas_backup_password"
 private val store get()=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
 private fun key():SecretKey {
  (store.getKey(alias,null) as? SecretKey)?.let {return it}
  return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run {
   init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
   generateKey()
  }
 }
 fun encrypt(password:CharArray):String {
  val plain=password.concatToString().toByteArray(Charsets.UTF_8)
  return try {
   val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply {init(Cipher.ENCRYPT_MODE,key());updateAAD("FPB-PASSWORD-1".toByteArray())}
   val encrypted=cipher.doFinal(plain)
   android.util.Base64.encodeToString(ByteBuffer.allocate(1+cipher.iv.size+encrypted.size).put(cipher.iv.size.toByte()).put(cipher.iv).put(encrypted).array(),android.util.Base64.NO_WRAP)
  } finally {plain.fill(0);password.fill('\u0000')}
 }
 fun decrypt(value:String):CharArray {
  val bytes=android.util.Base64.decode(value,android.util.Base64.NO_WRAP);require(bytes.size>13)
  val buffer=ByteBuffer.wrap(bytes);val iv=ByteArray(buffer.get().toInt() and 0xff).also(buffer::get);val encrypted=ByteArray(buffer.remaining()).also(buffer::get)
  val plain=Cipher.getInstance("AES/GCM/NoPadding").run {init(Cipher.DECRYPT_MODE,store.getKey(alias,null) as? SecretKey ?: error("Vuelve a configurar la contraseña del respaldo."),GCMParameterSpec(128,iv));updateAAD("FPB-PASSWORD-1".toByteArray());doFinal(encrypted)}
  return try {plain.toString(Charsets.UTF_8).toCharArray()} finally {plain.fill(0)}
 }
 fun clear() {store.deleteEntry(alias)}
}
