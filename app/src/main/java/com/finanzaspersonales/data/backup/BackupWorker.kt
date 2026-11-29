package com.finanzaspersonales.data.backup

import android.content.Context
import androidx.work.*
import com.finanzaspersonales.domain.repository.AutomaticBackupMode
import com.finanzaspersonales.domain.repository.BackupRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import dagger.hilt.android.qualifiers.ApplicationContext

@EntryPoint @InstallIn(SingletonComponent::class) interface BackupWorkerEntryPoint {fun backups():BackupRepository}
class AutomaticBackupWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
 override suspend fun doWork():Result {
  val repo=EntryPointAccessors.fromApplication(applicationContext,BackupWorkerEntryPoint::class.java).backups()
  return try {repo.backupToFolder();Result.success()} catch(e:SecurityException){Result.failure()} catch(e:Exception){if(runAttemptCount<3)Result.retry() else Result.failure()}
 }
}
class BackupScheduler @Inject constructor(@ApplicationContext private val context:Context) {
 private val work=WorkManager.getInstance(context);private val periodic="automatic-finance-backup";private val open="automatic-finance-backup-open"
 fun configure(mode:AutomaticBackupMode) {
  work.cancelUniqueWork(periodic)
  if(mode==AutomaticBackupMode.OFF || mode==AutomaticBackupMode.ON_APP_OPEN)return
  val days=if(mode==AutomaticBackupMode.DAILY)1L else 7L
  val request=PeriodicWorkRequestBuilder<AutomaticBackupWorker>(days,TimeUnit.DAYS).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build()
  work.enqueueUniquePeriodicWork(periodic,ExistingPeriodicWorkPolicy.UPDATE,request)
 }
 fun onAppOpen(mode:AutomaticBackupMode) {
  if(mode!=AutomaticBackupMode.ON_APP_OPEN)return
  val request=OneTimeWorkRequestBuilder<AutomaticBackupWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
  work.enqueueUniqueWork("$open-${LocalDate.now()}",ExistingWorkPolicy.KEEP,request)
 }
}
