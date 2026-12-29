package org.telegram.ui;

import android.app.job.JobParameters;
import android.app.job.JobService;

import org.telegram.messenger.ApplicationLoader;

public class VektorInboxJob extends JobService {

    @Override
    public boolean onStartJob(JobParameters params) {
        ApplicationLoader.postInitApplication();
        VektorInbox.background(() -> jobFinished(params, false));
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
