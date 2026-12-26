package com.dongwon.sleeptimeline;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.Toast;
import java.io.*;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.concurrent.*;

/** Only an explicitly confirmed, signed update of this same app can be installed. */
public final class AppUpdates {
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static WeakReference<MainActivity> current=new WeakReference<>(null);
    private static UpdateFeed ready;
    private static Intent confirmation;
    private static boolean checking,manual,waitingSettings,showing;
    private static int session=-1;
    private static long lastCheck=-1,started;
    private static final long DEBOUNCE=60000;

    private static File apk(Context c){return new File(c.getCacheDir(),"dayreport-update.apk");}
    private static MainActivity visible(){
        MainActivity a=current.get();
        return a==null||a.isFinishing()||a.isDestroyed()?null:a;
    }
    private static void message(Activity a,String text){
        if(a!=null)Toast.makeText(a,text,Toast.LENGTH_SHORT).show();
    }

    static void resume(MainActivity a){
        current=new WeakReference<>(a);
        if(confirmation!=null){launchConfirmation();return;}
        if(waitingSettings){
            waitingSettings=false;
            if(!a.getPackageManager().canRequestPackageInstalls()){
                ready=null;
                message(a,"설치를 보류했어. 설정에서 다시 확인할 수 있어.");
                return;
            }
        }
        if(ready!=null){offer();return;}
        check(a,false);
    }

    static void pause(MainActivity a){
        if(current.get()==a)current.clear();
    }

    static void check(MainActivity a,boolean user){
        if(visible()!=a||showing||waitingSettings)return;
        long now=SystemClock.elapsedRealtime();
        if(session!=-1&&now-started>10*60*1000)session=-1;
        if(session!=-1){if(user)message(a,"설치 확인을 기다리고 있어.");return;}
        if(checking){
            manual|=user;
            if(user)message(a,"업데이트를 확인하고 있어.");
            return;
        }
        if(!user&&lastCheck>=0&&now-lastCheck<DEBOUNCE)return;
        lastCheck=now;
        manual=user;
        checking=true;
        if(user)message(a,"업데이트 확인 중");
        Context app=a.getApplicationContext();
        worker.execute(()->{
            try{
                PackageInfo local=installed(app);
                UpdateFeed feed=UpdateFeed.latest();
                if(feed.code<=code(local)){
                    apk(app).delete();
                    main.post(()->finishCheck(null,"현재 버전이 최신이야."));
                    return;
                }
                feed.download(apk(app));
                verify(app,feed,local);
                main.post(()->finishCheck(feed,null));
            }catch(Exception e){
                main.post(()->finishCheck(null,"업데이트를 확인하지 못했어. 연결 상태를 확인하고 다시 시도해 줘."));
            }
        });
    }

    private static void finishCheck(UpdateFeed candidate,String result){
        checking=false;
        if(manual&&result!=null)message(visible(),result);
        manual=false;
        ready=candidate;
        if(ready!=null)offer();
    }

    private static int flags(){
        return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
    }
    private static PackageInfo installed(Context c)throws Exception{
        return c.getPackageManager().getPackageInfo(c.getPackageName(),flags());
    }
    private static long code(PackageInfo info){
        return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
    }
    private static Signature[] signers(PackageInfo p){
        if(Build.VERSION.SDK_INT<28)return p.signatures;
        return p.signingInfo==null?null:p.signingInfo.getApkContentsSigners();
    }
    private static void verify(Context c,UpdateFeed feed,PackageInfo local)throws Exception{
        PackageInfo remote=c.getPackageManager().getPackageArchiveInfo(apk(c).getAbsolutePath(),flags());
        Signature[] trusted=signers(local);
        if(remote==null||!feed.accepts(code(local),c.getPackageName(),remote.packageName,code(remote),
            remote.versionName,trusted!=null&&trusted.length>0&&Arrays.equals(trusted,signers(remote)))){
            apk(c).delete();
            throw new IOException("Untrusted app update");
        }
    }

    private static void offer(){
        MainActivity a=visible();
        if(a==null||ready==null||showing)return;
        if(!a.getPackageManager().canRequestPackageInstalls()){
            showing=true;
            AlertDialog dialog=new AlertDialog.Builder(a)
                .setTitle("dayreport "+ready.version+" 업데이트")
                .setMessage("새 버전을 받았어. 처음 한 번만 설정에서 dayreport의 ‘이 출처 허용’을 켜 줘. 돌아오면 설치 확인창이 열려.")
                .setNegativeButton("나중에",(d,w)->ready=null)
                .setOnCancelListener(d->ready=null)
                .setPositiveButton("설정 열기",(d,w)->{
                    try{
                        waitingSettings=true;
                        a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:"+a.getPackageName())));
                    }catch(RuntimeException ex){
                        waitingSettings=false;
                        ready=null;
                        message(a,"설정에서 dayreport의 출처 허용 여부를 확인해 줘.");
                    }
                }).create();
            dialog.setOnDismissListener(d->showing=false);
            dialog.show();
            return;
        }
        Context app=a.getApplicationContext();
        UpdateFeed candidate=ready;
        ready=null;
        checking=true;
        worker.execute(()->stage(app,candidate));
    }

    private static void stage(Context app,UpdateFeed feed){
        PackageInstaller installer=app.getPackageManager().getPackageInstaller();
        int id=-1;
        try{
            File file=apk(app);
            if(!feed.matches(file))throw new IOException("Update is not complete");
            verify(app,feed,installed(app));
            PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(app.getPackageName());
            params.setSize(feed.bytes);
            if(Build.VERSION.SDK_INT>=31)params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
            id=installer.createSession(params);
            final int created=id;
            try(PackageInstaller.Session install=installer.openSession(id)){
                try(InputStream in=new FileInputStream(file);OutputStream out=install.openWrite("base.apk",0,feed.bytes)){
                    byte[] buffer=new byte[32768];
                    int n;
                    while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
                    install.fsync(out);
                }
                Intent callback=new Intent(app,Result.class).setAction(app.getPackageName()+".UPDATE_RESULT");
                int flags=PendingIntent.FLAG_UPDATE_CURRENT;
                if(Build.VERSION.SDK_INT>=31)flags|=PendingIntent.FLAG_MUTABLE;
                PendingIntent target=PendingIntent.getBroadcast(app,id,callback,flags);
                main.post(()->{session=created;started=SystemClock.elapsedRealtime();checking=false;});
                install.commit(target.getIntentSender());
            }
        }catch(Exception e){
            if(id!=-1)try{installer.abandonSession(id);}catch(RuntimeException ignored){}
            main.post(()->{
                session=-1;
                checking=false;
                message(visible(),"업데이트 설치를 준비하지 못했어. 설정에서 다시 확인해 줘.");
            });
        }
    }

    private static void launchConfirmation(){
        MainActivity a=visible();
        if(a==null||confirmation==null)return;
        Intent intent=confirmation;
        confirmation=null;
        try{a.startActivity(intent);}
        catch(RuntimeException e){
            session=-1;
            message(a,"설치 화면을 열지 못했어. 기기의 앱 설치 설정을 확인해 줘.");
        }
    }

    public static final class Result extends BroadcastReceiver {
        @Override public void onReceive(Context c,Intent intent){
            int id=intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID,-1);
            if(id<0||id!=session)return;
            int status=intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
            if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
                confirmation=intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if(confirmation!=null){launchConfirmation();return;}
            }
            session=-1;
            confirmation=null;
            lastCheck=SystemClock.elapsedRealtime();
            if(status==PackageInstaller.STATUS_SUCCESS)apk(c).delete();
            else if(status!=PackageInstaller.STATUS_FAILURE_ABORTED)
                message(visible(),"업데이트 설치가 완료되지 않았어. 설정에서 다시 확인해 줘.");
        }
    }
}
