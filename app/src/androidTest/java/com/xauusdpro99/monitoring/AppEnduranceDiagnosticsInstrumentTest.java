package com.xauusdpro99.monitoring;

import android.content.Context;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Exercises the same start/report/stop operations as the UI using actual Android resource sampling.
 * A simulated heartbeat is explicitly non-LIVE and does not simulate 24 hours. */
@RunWith(AndroidJUnit4.class)
public class AppEnduranceDiagnosticsInstrumentTest {
    @Test public void localAuditStartsSamplesAndStopsWithoutFalselyCompleting24Hours(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppEnduranceDiagnostics.beginNew(c);
        long service=AppEnduranceDiagnostics.newServiceInstance();
        try{
            AppEnduranceDiagnostics.heartbeat(c,service,false);
            long n=SystemClock.elapsedRealtimeNanos();
            AppEnduranceDiagnostics.analysis(0,n,n+600_000_000L); // controlled duration fixture
            AppEnduranceDiagnostics.trim(15);
            String report=AppEnduranceDiagnostics.readSummary(c);
            assertTrue(report,report.startsWith("BERJALAN"));
            assertTrue(report,report.contains("Heartbeat: 1 | sample LIVE tervalidasi: 0"));
            assertTrue(report,report.contains("Pipeline semua TF: n=1, >500 ms=1"));
            assertTrue(report,report.contains("sinyal trim: 1"));
            assertFalse(report,report.contains("24 JAM BERLALU"));
            String saved=c.getSharedPreferences("endurance_diagnostics_v1",Context.MODE_PRIVATE).getString("audit","");
            assertFalse(saved.isEmpty());assertTrue(saved.length()<2000);
            assertEquals(1,EnduranceLedger.decode(saved).heartbeats);
            AppEnduranceDiagnostics.stopCurrent(c);
            assertTrue(AppEnduranceDiagnostics.readSummary(c).startsWith("DIHENTIKAN"));
            android.util.Log.i("EnduranceTest","LOCAL_ENDURANCE_START_SAMPLE_STOP_VERIFIED no_live_no_24h_claim");
        }finally{
            AppEnduranceDiagnostics.stopCurrent(c);
        }
    }
}
