package cn.zhixi.review;
import android.app.job.JobParameters;
import android.app.job.JobService;
public class SyncJob extends JobService {
    @Override public boolean onStartJob(JobParameters p){ProgressSync s=new ProgressSync(this);if(!s.due())return false;return s.sync(()->jobFinished(p,false));}
    @Override public boolean onStopJob(JobParameters p){return true;}
}

