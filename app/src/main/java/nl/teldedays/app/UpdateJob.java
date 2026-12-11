package nl.teldedays.app;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Background job: refreshes the calendar and the widget every few hours. */
public class UpdateJob extends JobService {

    @Override
    public boolean onStartJob(JobParameters params) {
        // Just updated (e.g. by the app itself)? Then there is nothing to do yet.
        long last = Updater.data(this).getLong("tried", 0);
        if (System.currentTimeMillis() - last < 30 * 60 * 1000L) return false;
        new Thread(() -> {
            Updater.run(getApplicationContext());
            jobFinished(params, false);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true; // try again later
    }
}
