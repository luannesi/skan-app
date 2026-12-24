package br.luan.scancam

import android.app.job.JobParameters
import android.app.job.JobService
import android.util.Log
import kotlin.concurrent.thread

/** Envio agendado, quando há rede. */
class NuvemJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        thread(name = "nuvem") {
            val repetir =
                try {
                    Nuvem.de(this).enviar()
                } catch (e: RuntimeException) {
                    Log.e("Skan", "nuvem", e)
                    true
                }
            jobFinished(params, repetir)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = true
}
