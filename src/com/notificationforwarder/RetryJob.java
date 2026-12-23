package com.notificationforwarder;

import android.app.job.JobParameters;
import android.app.job.JobService;

public class RetryJob extends JobService {
    @Override
    public boolean onStartJob(final JobParameters params) {
        Outbox.IO.execute(new Runnable() {
            @Override public void run() {
                long next = Outbox.drain(getApplicationContext(),
                        Outbox.BACKGROUND_BUDGET_MS);
                // Finish first: rescheduling the same id while running would cancel this run.
                jobFinished(params, false);
                if (next >= 0) Outbox.schedule(getApplicationContext(), next);
            }
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
