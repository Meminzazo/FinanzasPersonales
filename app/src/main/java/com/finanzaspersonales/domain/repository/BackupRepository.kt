package com.finanzaspersonales.domain.repository

import kotlinx.coroutines.flow.Flow

enum class AutomaticBackupMode { OFF, ON_APP_OPEN, DAILY, WEEKLY }
data class BackupState(
 val folderUri:String?=null,
 val folderName:String?=null,
 val mode:AutomaticBackupMode=AutomaticBackupMode.OFF,
 val retention:Int=10,
 val retentionEnabled:Boolean=false,
 val lastBackup:String="Todavía no has creado un respaldo",
 val lastFile:String?=null,
 val error:String?=null
) {val configured get()=folderUri!=null}

/** File locations are opaque to the domain; the data layer resolves provider URIs. */
interface BackupRepository {
 val state:Flow<BackupState>
 suspend fun configureFolder(uri:String,name:String,password:CharArray)
 suspend fun disconnectFolder()
 suspend fun setMode(mode:AutomaticBackupMode)
 suspend fun setRetention(count:Int)
 suspend fun backupToFolder()
 suspend fun export(destination:String,password:CharArray)
 suspend fun restore(source:String,password:CharArray)
 suspend fun exportSafety(destination:String)
}
