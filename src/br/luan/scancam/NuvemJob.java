package br.luan.scancam;
import android.app.job.*;
public class NuvemJob extends JobService {
  @Override public boolean onStartJob(final JobParameters p) {
    if (Nuvem.rodando) return false; Nuvem.rodando = true;
    new Thread("nuvem") { public void run() { boolean r = true; try { r = Nuvem.enviarPendentes(getApplicationContext()); } catch (Throwable e) { android.util.Log.e("ScanCam", "nuvem", e); } finally { Nuvem.rodando = false; } Motor.avisar("nuvem"); jobFinished(p, r); } }.start();
    return true;
  }
  @Override public boolean onStopJob(JobParameters p) { return true; }
}
