package com.dongwon.sleeptimeline;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import com.dongwon.sleeptimeline.DashboardView;
import com.dongwon.sleeptimeline.Models;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/* loaded from: classes.dex */
final class DashboardView extends View {
    private static final int BG = -16184560;
    private static final int BLUE = -8869889;
    private static final int BLUE_DARK = -14863270;
    private static final int CARD = -15394784;
    private static final int CARD_2 = -14999767;
    private static final long HOUR_MS = 3600000;
    private static final int LINE = -13617341;
    private static final long MIN_HOURLY_APP = 600000;
    private static final long MIN_VISIBLE_APP = 600000;
    private static final int MUTED = -5919300;
    private static final int SUBTLE = -9274485;
    private static final int TEXT = -854534;
    private final Actions actions;
    private int appListPage;
    private int appsPerPage;
    private final Runnable clockRefresh;
    private final RectF[] dateRects;
    private final SimpleDateFormat dateTitleFormat;
    private List<Models.DayRecord> days;
    private float downX;
    private float downY;
    private String errorMessage;
    private final RectF firstNavRect;
    private final Map<Long, List<HourlyBucket>> hourlyBucketsByDay;
    private boolean loading;
    private boolean moved;
    private final RectF nextPageRect;
    private int page;
    private final Paint paint;
    private boolean permissionGranted;
    private final RectF permissionRect;
    private final RectF previousPageRect;
    private final RectF refreshRect;
    private final RectF blockRect=new RectF();
    private final RectF historyRect=new RectF(), filterRect=new RectF();
    private boolean showAllApps;
    private int safeInsetBottom;
    private int safeInsetTop;
    private final RectF secondNavRect;
    private final RectF thirdNavRect=new RectF();
    private final RectF fifthNavRect=new RectF();
    private final RectF diaryNavRect=new RectF();
    private final List<RectF> appRowRects=new ArrayList<>();
    private final List<Models.AppTotal> appRowItems=new ArrayList<>();
    private final RectF sleepGapRect=new RectF();
    private long gapStart=-1,gapEnd=-1;
    private org.json.JSONArray sleepRecords=new org.json.JSONArray();
    private int selectedDay;
    private final SimpleDateFormat timeFormat;
    private final RectF timelineRect;
    private final int touchSlop;
    private final RectF[] weekBarRects;

    interface Actions {
        void openUsageAccessSettings();
        void openBlockSettings();

        void refreshData();
        void pickUsageDay(long selected);
        void loadUsageWindow(long selected,long end);
        void openWebPage(String tab);
        void confirmSleepErase(List<long[]> records);
        void showSleepCandidates(long day,long start,long end);

        void showAppsAt(long hourStart, List<Models.Session> sessions, List<long[]> sleeps);

        void showAppSessions(Models.AppTotal total, long dayStart);
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class HourlyAppUsage {
        final Models.AppMeta app;
        final long duration;

        HourlyAppUsage(Models.AppMeta appMeta, long j) {
            this.app = appMeta;
            this.duration = j;
        }
    }

    private static final class HourlyBucket {
        final List<HourlyAppUsage> apps;
        final boolean fallbackTopThree;
        final Set<String> packages;
        final long totalDuration;

        HourlyBucket(List<HourlyAppUsage> list, Set<String> set, long j, boolean z) {
            this.apps = list;
            this.packages = set;
            this.totalDuration = j;
            this.fallbackTopThree = z;
        }
    }

    DashboardView(Context context, Actions actions) {
        super(context);
        this.paint = new Paint(1);
        this.refreshRect = new RectF();
        this.permissionRect = new RectF();
        this.timelineRect = new RectF();
        this.firstNavRect = new RectF();
        this.secondNavRect = new RectF();
        this.previousPageRect = new RectF();
        this.nextPageRect = new RectF();
        this.dateRects = new RectF[7];
        this.weekBarRects = new RectF[7];
        this.timeFormat = new SimpleDateFormat("HH:mm", Locale.KOREA);
        this.dateTitleFormat = new SimpleDateFormat("M월 d일 EEEE", Locale.KOREA);
        this.hourlyBucketsByDay = new LinkedHashMap();
        this.days = new ArrayList();
        this.selectedDay = 6;
        this.appsPerPage = 4;
        this.clockRefresh = new Runnable() { // from class: com.dongwon.sleeptimeline.DashboardView.1
            @Override // java.lang.Runnable
            public void run() {
                DashboardView.this.invalidate();
                DashboardView.this.postDelayed(this, 60000L);
            }
        };
        this.actions = actions;
        compactAcross=context.getSharedPreferences("settings",0).getBoolean("hoursAcross",false);
        setBackgroundColor(BG);
        setFocusable(true);
        ViewConfiguration viewConfiguration = ViewConfiguration.get(context);
        this.touchSlop = viewConfiguration.getScaledTouchSlop();
        for (int i = 0; i < 7; i++) {
            this.dateRects[i] = new RectF();
            this.weekBarRects[i] = new RectF();
        }
    }

    @Override // android.view.View
    public WindowInsets onApplyWindowInsets(WindowInsets windowInsets) {
        // Parent host applies system-bar, cutout and IME insets for both views.
        this.safeInsetTop=0;this.safeInsetBottom=0;invalidate();return windowInsets;
    }

    @Override // android.view.View
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        removeCallbacks(this.clockRefresh);
        post(this.clockRefresh);
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        cancelGesture();
        removeCallbacks(this.clockRefresh);
        super.onDetachedFromWindow();
    }

    void setPermissionGranted(boolean z) {
        this.permissionGranted = z;
        this.loading = false;
        this.errorMessage = null;
        invalidate();
    }

    void setLoading(boolean z) {
        if(z)cancelGesture();
        this.loading = z;
        this.errorMessage = null;
        invalidate();
    }

    void setData(List<Models.DayRecord> list) {
        if (list == null) {
            list = new ArrayList<>();
        }
        long chosen=this.pendingDayStart>0?this.pendingDayStart:this.selectedDay<this.days.size()?this.days.get(this.selectedDay).dayStart:-1;
        this.pendingDayStart=-1;
        this.days = list;
        rebuildHourlyCache();
        this.selectedDay = Math.max(0, this.days.size() - 1);
        for(int n=0;n<this.days.size();n++)if(this.days.get(n).dayStart==chosen)this.selectedDay=n;
        this.appListPage = 0;
        this.loading = false;
        this.errorMessage = null;
        invalidate();
    }

    void setError(String str) {
        this.loading = false;
        this.errorMessage = str;
        invalidate();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        Canvas canvas2;
        super.onDraw(canvas);
        grid=null;
        timelineRect.setEmpty();
        axisSwitch.setEmpty();
        sleepGapRect.setEmpty();
        canvas.drawColor(BG);
        float dp = dp(14.0f);
        float width = getWidth() - dp(14.0f);
        float dp2 = dp(56.0f);
        float height = (getHeight() - this.safeInsetBottom) - dp2;
        float dp3 = this.safeInsetTop + dp(10.0f);

        this.refreshRect.set(width - dp(70.0f), dp3, width, dp(38.0f) + dp3);
        drawRoundRect(canvas, this.refreshRect, dp(18.0f), CARD_2);
        drawText(canvas, this.loading ? "읽는 중" : "새로고침", this.refreshRect.centerX(), this.refreshRect.centerY() + dp(5.0f), 11.0f, this.loading ? SUBTLE : BLUE, true, Paint.Align.CENTER);
        historyRect.setEmpty();
        filterRect.setEmpty();
        if(permissionGranted){
            long chosen=selectedDay<days.size()?days.get(selectedDay).dayStart:System.currentTimeMillis();
            String label=new SimpleDateFormat("yy.MM.dd",Locale.KOREA).format(new Date(chosen))+" ▾";
            historyRect.set(refreshRect.left-dp(88),dp3,refreshRect.left-dp(6),refreshRect.bottom);
            drawRoundRect(canvas,historyRect,dp(16),CARD_2);
            drawText(canvas,label,historyRect.centerX(),historyRect.centerY()+dp(4),11,BLUE,true,Paint.Align.CENTER);
        }
        float right=(permissionGranted?historyRect.left:refreshRect.left)-dp(6);
        blockRect.set(right-dp(60),dp3,right,refreshRect.bottom);
        boolean active=AppBlockService.connected;
        drawRoundRect(canvas,blockRect,dp(18),CARD_2);
        drawText(canvas,active?"차단 중":"앱 차단",blockRect.centerX(),blockRect.centerY()+dp(4),
                 Math.min(11,dp(13)/sp(1)),active?0xff7be3bc:BLUE,true,Paint.Align.CENTER);
        float titleSize=Math.min(25,(blockRect.left-dp-dp(6))/sp(4.2f));
        if(titleSize>=10)drawText(canvas,"사용시간",dp,dp3+dp(19)+sp(titleSize)*.34f,titleSize,TEXT,true,Paint.Align.LEFT);
        float drawDateSelector = drawDateSelector(canvas, dp, width, dp3 + dp(46.0f));
        float dp4 = height - dp(10.0f);
        if (!this.permissionGranted) {
            drawPermissionCard(canvas, dp, width, drawDateSelector + dp(8.0f), dp4);
            canvas2 = canvas;
        } else if (this.errorMessage != null) {
            canvas2 = canvas;
            drawMessageCard(canvas2, dp, width, dp(8.0f) + drawDateSelector, dp4, "기록을 불러오지 못했습니다", this.errorMessage, true);
        } else if (this.days.isEmpty()) {
            canvas2 = canvas;
            drawMessageCard(canvas2, dp, width, dp(8.0f) + drawDateSelector, dp4, this.loading ? "사용 기록을 읽는 중" : "표시할 기록이 없습니다", this.loading ? "잠시만 기다려 주세요." : "새로고침을 눌러 다시 확인해 주세요.", false);
        } else {
            Models.DayRecord dayRecord = this.days.get(Math.min(this.selectedDay, this.days.size() - 1));
            if (this.page == 0) {
                canvas2 = canvas;
                drawTimelinePage(canvas2, dayRecord, dp, width, drawDateSelector + dp(6.0f), dp4);
            } else {
                canvas2 = canvas;
                drawAppsPage(canvas2, dayRecord, dp, width, drawDateSelector + dp(6.0f), dp4);
            }
        }
        drawBottomNavigation(canvas2, height, dp2);
        if(erasing && grid!=null)drawEraseHeader(canvas2,dp,dp3,width);
    }

    private float drawDateSelector(Canvas canvas, float f, float f2, float f3) {
        long timeInMillis;
        float dp = dp(3.0f);
        float f4 = ((f2 - f) - (6.0f * dp)) / 7.0f;
        Calendar calendar = Calendar.getInstance();
        setStartOfDay(calendar);
        int i = 0;
        while (i < 7) {
            if (i < this.days.size()) {
                timeInMillis = this.days.get(i).dayStart;
            } else {
                Calendar calendar2 = (Calendar) calendar.clone();
                calendar2.add(6, i - 6);
                timeInMillis = calendar2.getTimeInMillis();
            }
            Calendar calendar3 = Calendar.getInstance();
            calendar3.setTimeInMillis(timeInMillis);
            float f5 = f + (i * (f4 + dp));
            RectF rectF = this.dateRects[i];
            rectF.set(f5, f3, f5 + f4, dp(48.0f) + f3);
            boolean z = i == this.selectedDay;
            if (z) {
                drawRoundRect(canvas, rectF, dp(15.0f), BLUE_DARK);
            }
            drawText(canvas, new SimpleDateFormat("E", Locale.KOREA).format(new Date(timeInMillis)), rectF.centerX(), dp(16.0f) + f3, 9.0f, z ? BLUE : SUBTLE, true, Paint.Align.CENTER);
            drawText(canvas, String.valueOf(calendar3.get(5)), rectF.centerX(), f3 + dp(38.0f), 15.0f, z ? TEXT : MUTED, true, Paint.Align.CENTER);
            i++;
        }
        return dp(54.0f) + f3;
    }

    private void drawTimelinePage(Canvas canvas, Models.DayRecord dayRecord, float f, float f2, float f3, float f4) {
        boolean compact=f4-f3<dp(340);
        if(!compact){
            RectF rectF = new RectF(f, f3, f2, dp(62.0f) + f3);
            drawRoundRect(canvas, rectF, dp(18.0f), CARD);
            float f5 = (f2 - f) / 3.0f;
            drawCompactMetric(canvas, "첫 사용", valueTime(dayRecord.firstUse), f + (0.5f * f5), f3 + dp(17.0f));
            drawCompactMetric(canvas, "마지막", valueTime(dayRecord.lastUse), f + (1.5f * f5), f3 + dp(17.0f));
            drawCompactMetric(canvas, "실사용", formatDuration(dayRecord.uniqueDuration), f + (2.5f * f5), f3 + dp(17.0f));
            this.paint.setColor(LINE);
            this.paint.setStrokeWidth(dp(1.0f));
            float f6 = f + f5;
            canvas.drawLine(f6, f3 + dp(12.0f), f6, f3 + dp(50.0f), this.paint);
            float f7 = f + (f5 * 2.0f);
            canvas.drawLine(f7, f3 + dp(12.0f), f7, f3 + dp(50.0f), this.paint);
        }else if(f4-f3>=dp(150)){
            String summary="첫 사용 "+valueTime(dayRecord.firstUse)+"   마지막 "+valueTime(dayRecord.lastUse)+"   실사용 "+formatDuration(dayRecord.uniqueDuration);
            drawText(canvas,summary,(f+f2)/2,f3+dp(15),10,TEXT,true,Paint.Align.CENTER);
        }
        float dp = f3 + dp(compact?(f4-f3>=dp(150)?24:0):68);
        if(f4-f3>=dp(110)){
            sleepGapRect.set(f,dp,f2,dp(30.0f)+dp);
            long[] gap=unusedGap(dayRecord);gapStart=gap[0];gapEnd=gap[1];
            drawRoundRect(canvas,sleepGapRect,dp(11.0f),-15657182);
            String action="수면 보기";
            float buttonLeft=f2-dp(65.0f);
            drawText(canvas,ellipsizeToWidth(buildUnusedNote(dayRecord),buttonLeft-f-dp(18.0f),10.0f),f+dp(10.0f),dp+dp(20.0f),10.0f,BLUE,true,Paint.Align.LEFT);
            drawRoundRect(canvas,new RectF(buttonLeft,dp+dp(3.0f),f2-dp(4.0f),dp+dp(27.0f)),dp(8.0f),BLUE_DARK);
            drawText(canvas,action,(buttonLeft+f2-dp(4.0f))/2,dp+dp(19.0f),10.0f,TEXT,true,Paint.Align.CENTER);
        }
        float cardTop = sleepGapRect.isEmpty()?f3:sleepGapRect.bottom+dp(6);
        drawRoundRect(canvas,new RectF(f,cardTop,f2,f4),dp(16),CARD);
        boolean shortCard = f4-cardTop < dp(185);
        float header = shortCard ? 0 : dp(36);
        float footer = f4-cardTop < dp(110) ? 0 : dp(26);
        timelineRect.set(f+dp(10),cardTop+header,f2-dp(10),f4-footer);
        if (timelineRect.height() < dp(44)) return;
        boolean wide = timelineRect.width() >= dp(600);
        boolean across = wide || compactAcross || timelineRect.height() < dp(196);
        if (!shortCard) {
            String title = dateTitleFormat.format(new Date(dayRecord.dayStart)) + " · 24시간";
            drawText(canvas,title,f+dp(12),cardTop+dp(23),13,TEXT,true,Paint.Align.LEFT);
            if (!wide && timelineRect.height() >= dp(196)) {
                axisSwitch.set(f2-dp(84),cardTop+dp(3),f2-dp(8),cardTop+dp(33));
                drawRoundRect(canvas,axisSwitch,dp(9),CARD_2);
                drawText(canvas,across?"세로 보기":"가로 보기",axisSwitch.centerX(),axisSwitch.centerY()+dp(4),11,BLUE,true,Paint.Align.CENTER);
            }
        }
        drawHourlyTimeline(canvas,dayRecord,new RectF(timelineRect),across);
        if (footer>0) drawTimelineLegend(canvas,dayRecord,f+dp(12),f4-dp(9),f2-dp(12));
    }

    // 같은 좌표계를 그리기와 터치에 사용한다. 작은 화면은 오전·오후를 나란히 놓는다.
    static final class HourGrid {
        final boolean across;
        final int columns, rows;
        final float width, height, density;
        HourGrid(boolean across,float width,float height,float density) {
            this.density=density;
            this.across=across;
            columns=across?24:height<24*17*density?2:1;
            rows=24/columns;
            this.width=width/columns;
            this.height=height/rows;
        }
        // 막대의 실제 분 눈금에 맞춘다. 드래그 중에만 양 끝을 0분/60분에 붙인다.
        long offsetAt(float x,float y,boolean dragging){
            if(width<=0 || height<=0)return -1;
            if(dragging){
                x=Math.max(0,Math.min(x,width*columns-.01f));
                y=Math.max(0,Math.min(y,height*rows-.01f));
            }
            int hour=hourAt(x,y);
            if(hour<0 || hour>=24)return -1;
            float dx=x-hour/rows*width,dy=y-hour%rows*height;
            if(!dragging){
                float gap=across?Math.min(3*density,width*.10f):Math.min(2*density,height*.09f);
                if(across?(dx<gap || dx>width-gap):(dy<gap || dy>height-gap))return -1;
            }
            float offset=across?dy-5*density:dx-25*density;
            float length=across?height-28*density:width-33*density;
            if(length<=0 || (!dragging && (offset<0 || offset>length)))return -1;
            long within=Math.round(HOUR_MS*offset/length);
            return hour*HOUR_MS+Math.max(0,Math.min(dragging?HOUR_MS:HOUR_MS-1,within));
        }
        int hourAt(float x,float y) {
            if (x<0 || y<0 || x>=width*columns || y>=height*rows) return -1;
            return (int)(x/width)*rows+(int)(y/height);
        }
    }
    private HourGrid grid;
    private final RectF axisSwitch = new RectF();
    private boolean compactAcross;

    private void drawHourlyTimeline(Canvas canvas,Models.DayRecord day,RectF area,boolean across) {
        float ruler = across ? dp(16) : dp(19);
        grid = new HourGrid(across,area.width()-(across?ruler:0),area.height()-(across?0:ruler),dp(1));
        float x0=area.left+(across?ruler:0), y0=area.top+(across?0:ruler);
        timelineRect.left=x0;
        timelineRect.top=y0;
        float w=grid.width,h=grid.height;
        float label=across?dp(18):dp(25);
        int current=isToday(day.dayStart)?Calendar.getInstance().get(Calendar.HOUR_OF_DAY):-1;
        if (across) {
            for (int m=0;m<=60;m+=h<dp(95)?30:10) {
                float y=y0+dp(5)+(h-label-dp(10))*m/60;
                drawText(canvas,""+m,x0-dp(4),y+dp(3),9,MUTED,false,Paint.Align.RIGHT);
            }
        } else {
            for (int col=0;col<grid.columns;col++) {
                float left=x0+col*w+label;
                for (int m=0;m<=60;m+=w<dp(190)?20:10) {
                    float x=left+(w-label-dp(8))*m/60;
                    drawText(canvas,""+m,x,y0-dp(5),9,MUTED,false,Paint.Align.CENTER);
                }
            }
        }
        List<long[]> erasePreview=erasing?selectedSleeps(sleepSpans,pressTime,dragTime):Collections.emptyList();
        for (int hour=0;hour<24;hour++) {
            float x=x0+hour/grid.rows*w, y=y0+hour%grid.rows*h;
            boolean now=hour==current;
            float gap=across?Math.min(dp(3),w*.10f):Math.min(dp(2),h*.09f);
            RectF bar=across?new RectF(x+gap,y+dp(5),x+w-gap,y+h-label-dp(5))
                            :new RectF(x+label,y+gap,x+w-dp(8),y+h-gap);
            float r=Math.min(dp(4),Math.min(bar.width(),bar.height())*.25f);
            drawRoundRect(canvas,bar,r,0xff202c3c);
            paint.setStrokeWidth(dp(.8f));
            paint.setColor(0xff425268);
            for(int i=1;i<6;i++) {
                float tx=bar.left+bar.width()*i/6,ty=bar.top+bar.height()*i/6;
                if(across)canvas.drawLine(bar.left,ty,bar.right,ty,paint);
                else canvas.drawLine(tx,bar.top,tx,bar.bottom,paint);
            }
            long start=day.dayStart+hour*HOUR_MS;
            Path clip=new Path();
            clip.addRoundRect(bar,r,r,Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            for(long[] span:sleepIn(sleepSpans,start,start+HOUR_MS)){
                boolean nap=span[2]==1;
                drawSpan(canvas,bar,across,start,span,nap?NAP_COLOR:SLEEP_COLOR,nap?"낮잠":"수면",true);
            }
            // 시간대에 잘라 그리기 전에 원래 수면 기록 단위로 선택한다.
            if(erasing)for(long[] span:sleepIn(erasePreview,start,start+HOUR_MS))
                drawSpan(canvas,bar,across,start,span,0xfffb8b98,"지우기",true);
            for(AppRun run:appRuns(tenMinuteSlots(day,hour),start)){
                drawSpan(canvas,bar,across,start,run.span,run.app.color,run.app.label,false);
            }
            // 짧은 앱 사용도 10분 단위 앱 표시 위에 얇은 금색 눈금으로 남긴다.
            paint.setColor(0xffffcd75);
            for(long[] u:sleepIn(phoneChecks,start,start+HOUR_MS)){
                float a=(float)(u[0]-start)/HOUR_MS,b=(float)(u[1]-start)/HOUR_MS;
                if(across){
                    float y1=bar.top+a*bar.height();
                    canvas.drawRect(bar.left,y1,bar.left+dp(3),Math.max(y1+dp(1),bar.top+b*bar.height()),paint);
                }else{
                    float x1=bar.left+a*bar.width();
                    canvas.drawRect(x1,bar.top,Math.max(x1+dp(1),bar.left+b*bar.width()),bar.top+dp(3),paint);
                }
            }
            canvas.restore();
            if(now){
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(1.5f));
                paint.setColor(BLUE);
                canvas.drawRoundRect(bar,r,r,paint);
                paint.setStyle(Paint.Style.FILL);
            }
            boolean dense=across && w<sp(16);
            if(!dense || hour%2==0 || now){
                String name=dense?String.valueOf(hour):String.format(Locale.KOREA,"%02d",hour);
                float font=dense?Math.min(9,w/sp(1)/1.25f):10;
                drawText(canvas,name,across?x+w/2:x+dp(10),across?y+h-dp(4):y+h/2+dp(3.5f),
                        font,now?BLUE:hourlyBucket(day,hour).apps.isEmpty()?MUTED:TEXT,true,Paint.Align.CENTER);
            }
        }
    }

    // 연속한 같은 패키지의 칸만 묶는다. 빈 시간, 다른 앱, 정각은 넘지 않는다.
    static final class AppRun {
        final Models.AppMeta app;
        final long[] span;
        AppRun(Models.AppMeta app,long[] span){this.app=app;this.span=span;}
    }

    static List<AppRun> appRuns(Models.AppTotal[] slots,long start){
        List<AppRun> result=new ArrayList<>();
        AppRun last=null;
        for(int i=0;i<slots.length;i++){
            if(slots[i]==null)continue;
            Models.AppMeta app=slots[i].app;
            for(long[] span:slotSpans(slots[i],start,i)){
                if(last!=null && last.span[1]==span[0] && app.packageName.equals(last.app.packageName)){
                    last.span[1]=span[1];
                }else{
                    last=new AppRun(app,span);
                    result.add(last);
                }
            }
        }
        return result;
    }

    // 이름이 다 들어가지 않을 때만 짧은 이름을 쓴다. 한글과 이모지를 중간에서 자르지 않는다.
    static String shortAppName(String name,int count){
        if("YouTube".equalsIgnoreCase(name))return count==1?"Y":"YT";
        java.text.BreakIterator it=java.text.BreakIterator.getCharacterInstance(Locale.KOREA);
        it.setText(name);
        int end=it.next(count);
        return end==java.text.BreakIterator.DONE?name:name.substring(0,end).trim();
    }

    private void drawAppName(Canvas canvas,RectF fill,int color,String label,boolean across){
        if(label==null)return;
        String name=label.trim();
        if(name.isEmpty())return;
        // 가로 보기에서는 긴 세로 막대의 길이 방향을 따라 쓴다.
        boolean rotate=across && fill.height()>fill.width();
        float width=(rotate?fill.height():fill.width())-dp(2);
        float height=(rotate?fill.width():fill.height())-dp(1);
        if(width<dp(4)||height<dp(8))return;
        paint.setTypeface(Typeface.create("sans",Typeface.BOLD));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(labelColor(color));
        float max=Math.min(Math.min(sp(10),dp(12)),height*.82f);
        float min=Math.min(max,dp(8));
        if(!fitName(name,width,max,min)){
            String brief=shortAppName(name,2);
            if(!fitName(brief,width,max,min)){
                brief=shortAppName(name,1);
                if(!fitName(brief,width,max,min))return;
            }
            name=brief;
        }
        canvas.save();
        canvas.clipRect(fill);
        canvas.translate(fill.centerX(),fill.centerY());
        if(rotate)canvas.rotate(-90);
        canvas.drawText(name,0,-(paint.ascent()+paint.descent())/2,paint);
        canvas.restore();
    }

    private boolean fitName(String name,float width,float max,float min){
        for(float size=max;;size=Math.max(min,size-dp(1))){
            paint.setTextSize(size);
            if(paint.measureText(name)<=width)return true;
            if(size<=min)return false;
        }
    }

    private void drawSpan(Canvas canvas,RectF bar,boolean across,long start,long[] span,int color,String label,boolean isSleep){
        float from=(float)(span[0]-start)/HOUR_MS,to=(float)(span[1]-start)/HOUR_MS;
        RectF fill=new RectF(bar);
        if(across){
            fill.top+=bar.height()*from;
            fill.bottom=Math.max(fill.top+dp(1),bar.top+bar.height()*to);
        }else{
            fill.left+=bar.width()*from;
            fill.right=Math.max(fill.left+dp(1),bar.left+bar.width()*to);
        }
        paint.setColor(color);
        canvas.drawRect(fill,paint);
        if(!isSleep){
            drawAppName(canvas,fill,color,label,across);
            return;
        }
        if(fill.height()<sp(11)||fill.width()<sp(20))return;
        String range=minuteRange(span[0],span[1],start);
        String text=label+"  "+range;
        if(textWidth(text,9)+dp(6)>fill.width())text=label;
        if(textWidth(text,9)+dp(5)<=fill.width())
            drawText(canvas,text,fill.centerX(),fill.centerY()+sp(3),9,labelColor(color),true,Paint.Align.CENTER);
    }

    // 칸 안에서 그 앱을 쓴 구간(칸 경계로 자름). 1분 안에 다시 이어 쓴 것은 한 구간으로 합친다.
    static List<long[]> slotSpans(Models.AppTotal slot, long hourStart, int index) {
        long from = hourStart + index * SLOT_MS, to = from + SLOT_MS;
        List<long[]> spans = new ArrayList<>();
        for (Models.Session session : slot.sessions) {
            long a = Math.max(from, session.start), b = Math.min(to, session.end);
            if (b > a) spans.add(new long[]{a, b});
        }
        Collections.sort(spans, new Comparator<long[]>() {
            public int compare(long[] x, long[] y) {
                return Long.compare(x[0], y[0]);
            }
        });
        List<long[]> out = new ArrayList<>();
        for (long[] span : spans) {
            if (!out.isEmpty() && span[0] - out.get(out.size() - 1)[1] <= 60000L) {
                out.get(out.size() - 1)[1] = Math.max(out.get(out.size() - 1)[1], span[1]);
            } else {
                out.add(span);
            }
        }
        return out;
    }

    // 시작 분은 내림, 끝 분은 올림. 다음 정각까지 이어지면 60으로 적는다.
    static String minuteRange(long start, long end, long hourStart) {
        long from = Math.max(0, Math.min(59, (start - hourStart) / 60000));
        long to = Math.max(from + 1, Math.min(60, (end - hourStart + 59999) / 60000));
        return String.format(Locale.KOREA, "%02d–%02d", from, to);
    }

    static final int SLEEP_COLOR = 0xFFAAA1FF, NAP_COLOR = 0xFF84D9CA;

    // 확정 기록 중 [from, to)와 겹치는 부분. {시작, 끝, 낮잠이면 1}.
    static List<long[]> sleepIn(List<long[]> spans, long from, long to) {
        List<long[]> out = new ArrayList<>();
        for (long[] s : spans) {
            if (s[0] < to && s[1] > from) {
                out.add(new long[]{Math.max(from, s[0]), Math.min(to, s[1]), s[2]});
            }
        }
        return out;
    }

    // 빨강과 하늘색에서도 작은 글자가 잘 보이도록 상대 휘도로 글자색을 정한다.
    static int labelColor(int color) {
        int r = (color >> 16) & 255, g = (color >> 8) & 255, b = color & 255;
        double l=0.2126*linear(r)+0.7152*linear(g)+0.0722*linear(b);
        return l>0.179 ? 0xff000000 : 0xffffffff;
    }
    private static double linear(int channel){
        double s=channel/255.0;
        return s<=0.04045?s/12.92:Math.pow((s+0.055)/1.055,2.4);
    }

    static final int SLOTS_PER_HOUR = 6;
    static final long SLOT_MS = HOUR_MS / SLOTS_PER_HOUR;
    // 칸 안에서 휴대폰을 쓴 시간이 이보다 짧으면 비워 둔다. 몇 초 스친 사용이 10분 칸을 차지하지 않게.
    static final long MIN_SLOT_USE = 60000L;

    // 칸별 최다 사용 앱(그 칸 안에서 쓴 시간 포함). 사용이 없거나 너무 짧은 칸은 null.
    static Models.AppTotal[] tenMinuteSlots(Models.DayRecord dayRecord, int hour) {
        Models.AppTotal[] out = new Models.AppTotal[SLOTS_PER_HOUR];
        long hourStart = dayRecord.dayStart + hour * HOUR_MS;
        for (int i = 0; i < SLOTS_PER_HOUR; i++) {
            long from = hourStart + i * SLOT_MS, to = from + SLOT_MS;
            List<Models.Session> inSlot = new ArrayList<>();
            for (Models.Session session : dayRecord.sessions) {
                if (session.start < to && session.end > from) {
                    inSlot.add(session);
                }
            }
            if (Models.union(inSlot, from, to) < MIN_SLOT_USE) {
                continue;
            }
            for (List<Models.Session> app : Models.groupSessions(inSlot).values()) {
                long used = Models.union(app, from, to);
                if (out[i] == null || used > out[i].duration || (used == out[i].duration && app.get(0).app.label.compareToIgnoreCase(out[i].app.label) < 0)) {
                    out[i] = new Models.AppTotal(app.get(0).app, used, app);
                }
            }
        }
        return out;
    }

    private static boolean isToday(long j) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(j);
        Calendar calendar2 = Calendar.getInstance();
        if (calendar.get(0) != calendar2.get(0) || calendar.get(1) != calendar2.get(1) || calendar.get(6) != calendar2.get(6)) {
            return false;
        }
        return true;
    }

    private void rebuildHourlyCache() {
        this.hourlyBucketsByDay.clear();
        for (Models.DayRecord dayRecord : this.days) {
            ArrayList arrayList = new ArrayList(24);
            for (int i = 0; i < 24; i++) {
                arrayList.add(buildHourlyBucket(dayRecord, i));
            }
            this.hourlyBucketsByDay.put(Long.valueOf(dayRecord.dayStart), arrayList);
        }
    }

    private HourlyBucket hourlyBucket(Models.DayRecord dayRecord, int i) {
        List<HourlyBucket> list = this.hourlyBucketsByDay.get(Long.valueOf(dayRecord.dayStart));
        return (list == null || i < 0 || i >= list.size()) ? buildHourlyBucket(dayRecord, i) : list.get(i);
    }

    private static HourlyBucket buildHourlyBucket(Models.DayRecord dayRecord, int i) {
        long j = dayRecord.dayStart + (i * HOUR_MS);
        long j2 = HOUR_MS + j;
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        LinkedHashMap linkedHashMap2 = new LinkedHashMap();
        for (Models.Session session : dayRecord.sessions) {
            if (session.start < j2 && session.end > j) {
                linkedHashMap2.put(session.app.packageName, session.app);
                List list = (List) linkedHashMap.get(session.app.packageName);
                if (list == null) {
                    list = new ArrayList();
                    linkedHashMap.put(session.app.packageName, list);
                }
                list.add(new long[]{Math.max(j, session.start), Math.min(j2, session.end)});
            }
        }
        ArrayList arrayList = new ArrayList();
        for (Object rawEntry : linkedHashMap.entrySet()) {
            Map.Entry entry=(Map.Entry)rawEntry;
            long mergedDuration = mergedDuration((List) entry.getValue());
            if (mergedDuration > 0) {
                arrayList.add(new HourlyAppUsage((Models.AppMeta) linkedHashMap2.get(entry.getKey()), mergedDuration));
            }
        }
        Collections.sort(arrayList, new Comparator() { // from class: com.dongwon.sleeptimeline.DashboardView$$ExternalSyntheticLambda1
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return DashboardView.lambda$buildHourlyBucket$0((DashboardView.HourlyAppUsage) obj, (DashboardView.HourlyAppUsage) obj2);
            }
        });
        ArrayList arrayList2 = new ArrayList();
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            HourlyAppUsage hourlyAppUsage = (HourlyAppUsage) it.next();
            if (hourlyAppUsage.duration >= MIN_HOURLY_APP) {
                arrayList2.add(hourlyAppUsage);
            }
        }
        boolean z = arrayList2.isEmpty() && !arrayList.isEmpty();
        if (z) {
            arrayList2.addAll(arrayList.subList(0, Math.min(3, arrayList.size())));
        }
        LinkedHashSet linkedHashSet = new LinkedHashSet();
        Iterator it2 = arrayList2.iterator();
        long j3 = 0;
        while (it2.hasNext()) {
            HourlyAppUsage hourlyAppUsage2 = (HourlyAppUsage) it2.next();
            linkedHashSet.add(hourlyAppUsage2.app.packageName);
            j3 += hourlyAppUsage2.duration;
        }
        return new HourlyBucket(arrayList2, linkedHashSet, j3, z);
    }

    static /* synthetic */ int lambda$buildHourlyBucket$0(HourlyAppUsage hourlyAppUsage, HourlyAppUsage hourlyAppUsage2) {
        int compare = Long.compare(hourlyAppUsage2.duration, hourlyAppUsage.duration);
        return compare != 0 ? compare : hourlyAppUsage.app.label.compareToIgnoreCase(hourlyAppUsage2.app.label);
    }

    private static long mergedDuration(List<long[]> list) {
        if (list.isEmpty()) {
            return 0L;
        }
        Collections.sort(list, new Comparator() { // from class: com.dongwon.sleeptimeline.DashboardView$$ExternalSyntheticLambda0
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                int compare;
                compare = Long.compare(((long[]) obj)[0], ((long[]) obj2)[0]);
                return compare;
            }
        });
        long j = list.get(0)[0];
        long j2 = list.get(0)[1];
        long j3 = 0;
        for (int i = 1; i < list.size(); i++) {
            long[] jArr = list.get(i);
            if (jArr[0] <= j2) {
                j2 = Math.max(j2, jArr[1]);
            } else {
                j3 += Math.max(0L, j2 - j);
                j = jArr[0];
                j2 = jArr[1];
            }
        }
        return j3 + Math.max(0L, j2 - j);
    }

    private void drawTimelineLegend(Canvas canvas, Models.DayRecord dayRecord, float f, float f2, float f3) {
        int min = Math.min(4, dayRecord.totals.size());
        Calendar next = Calendar.getInstance();
        next.setTimeInMillis(dayRecord.dayStart);
        next.add(Calendar.DATE, 1);
        List<long[]> visible=sleepIn(sleepSpans,dayRecord.dayStart,next.getTimeInMillis());
        boolean slept=!visible.isEmpty(),hasMain=false;
        for(long[] span:visible)if(span[2]==0){hasMain=true;break;}
        if (min == 0 && !slept) {
            drawText(canvas, "기록 없음", f, f2, 10.0f, SUBTLE, false, Paint.Align.LEFT);
            return;
        }
        float f4 = f;
        if (slept) {
            String label=hasMain?"수면 · 꾹 눌러 드래그":"낮잠";
            this.paint.setColor(hasMain?SLEEP_COLOR:NAP_COLOR);
            canvas.drawCircle(dp(3.0f) + f4, f2 - dp(3.0f), dp(3.0f), this.paint);
            drawText(canvas, label, f4 + dp(10.0f), f2, 9.0f, MUTED, false, Paint.Align.LEFT);
            f4 += textWidth(label, 9.0f) + dp(22.0f);
            min = Math.min(3, min);
        }
        for (int i = 0; i < min; i++) {
            Models.AppTotal appTotal = dayRecord.totals.get(i);
            this.paint.setColor(appTotal.app.color);
            canvas.drawCircle(dp(3.0f) + f4, f2 - dp(3.0f), dp(3.0f), this.paint);
            String ellipsize = ellipsizeToWidth(appTotal.app.label, Math.min(dp(66),f3-f4-dp(10)),9);
            drawText(canvas, ellipsize, f4 + dp(10.0f), f2, 9.0f, MUTED, false, Paint.Align.LEFT);
            f4 += Math.min(dp(88.0f), textWidth(ellipsize, 9.0f) + dp(22.0f));
            if (f4 > f3 - dp(48.0f)) {
                return;
            }
        }
    }

    private void drawAppsPage(Canvas canvas, Models.DayRecord dayRecord, float f, float f2, float f3, float f4) {
        DashboardView dashboardView = this;
        float f5 = f;
        List<Models.AppTotal> filteredApps = visibleApps(dayRecord);
        RectF rectF = new RectF(f5, f3, f2, dashboardView.dp(204.0f) + f3);
        dashboardView.drawRoundRect(canvas, rectF, dashboardView.dp(24.0f), -15263459);
        dashboardView.drawText(canvas, formatDuration(sumAppDuration(dayRecord)), dashboardView.dp(20.0f) + f5, dashboardView.dp(35.0f) + f3, 24.0f, TEXT, true, Paint.Align.LEFT);
        dashboardView.drawText(canvas, "총 실제 실행 시간", f5 + dashboardView.dp(20.0f), f3 + dashboardView.dp(57.0f), 11.0f, MUTED, false, Paint.Align.LEFT);
        dashboardView.drawText(canvas, isToday(days.get(days.size()-1).dayStart)?"최근 7일":"선택한 7일", f2 - dashboardView.dp(20.0f), f3 + dashboardView.dp(35.0f), 11.0f, BLUE, true, Paint.Align.RIGHT);
        dashboardView.drawWeekBars(canvas, f5 + dashboardView.dp(20.0f), f2 - dashboardView.dp(18.0f), f3 + dashboardView.dp(74.0f), f3 + dashboardView.dp(168.0f));
        float dp = rectF.bottom + dashboardView.dp(12.0f);
        dashboardView.drawText(canvas, "앱별 사용시간", f5, dp + dashboardView.dp(19.0f), 16.0f, TEXT, true, Paint.Align.LEFT);
        Canvas canvas2 = canvas;
        float f6 = f2;
        String filter=showAllApps?"전체 "+filteredApps.size()+"개 · 요약 보기":"전체 "+dayRecord.totals.size()+"개 보기";
        filterRect.set(f6-dp(120),dp-dp(2),f6,dp+dp(28));
        drawRoundRect(canvas,filterRect,dp(10),CARD_2);
        drawText(canvas,filter,filterRect.centerX(),filterRect.centerY()+dp(4),11,BLUE,true,Paint.Align.CENTER);
        float dp2 = dp + dashboardView.dp(30.0f);
        float dp3 = dashboardView.dp(38.0f);
        float max = Math.max(dashboardView.dp(68.0f), (f4 - dp2) - dp3);
        float dp4 = dashboardView.dp(58.0f);
        dashboardView.appsPerPage = Math.max(1, (int) Math.floor(max / dp4));
        int max2 = Math.max(1, ((filteredApps.size() + dashboardView.appsPerPage) - 1) / dashboardView.appsPerPage);
        dashboardView.appListPage = Math.max(0, Math.min(dashboardView.appListPage, max2 - 1));
        if (filteredApps.isEmpty()) {
            RectF rectF2 = new RectF(f5, dp2, f6, f4 - dashboardView.dp(6.0f));
            dashboardView.drawRoundRect(canvas2, rectF2, dashboardView.dp(18.0f), CARD);
            dashboardView.drawText(canvas2, "저장된 앱 사용 기록이 없어", rectF2.centerX(), rectF2.centerY() - dashboardView.dp(3.0f), 15.0f, MUTED, true, Paint.Align.CENTER);
            dashboardView.drawText(canvas, "위 날짜를 눌러 다른 날을 확인해 줘.", rectF2.centerX(), rectF2.centerY() + dashboardView.dp(22.0f), 10.0f, SUBTLE, false, Paint.Align.CENTER);
            dashboardView.previousPageRect.setEmpty();
            dashboardView.nextPageRect.setEmpty();
            appRowRects.clear();
            appRowItems.clear();
            return;
        }
        appRowRects.clear();
        appRowItems.clear();
        int i = dashboardView.appListPage * dashboardView.appsPerPage;
        int min = Math.min(filteredApps.size(), dashboardView.appsPerPage + i);
        dashboardView.drawRoundRect(canvas2, new RectF(f5, dp2, f6, ((min - i) * dp4) + dp2), dashboardView.dp(21.0f), CARD);
        float f7 = dp2;
        int i2 = i;
        while (i2 < min) {
            dashboardView.drawCompactAppRow(canvas2, filteredApps.get(i2), f5, f6, f7, dp4);
            appRowRects.add(new RectF(f5, f7, f6, f7 + dp4));
            appRowItems.add(filteredApps.get(i2));
            float f8 = dp4;
            DashboardView dashboardView2 = dashboardView;
            float f9 = f7 + f8;
            if (i2 < min - 1) {
                dashboardView2.paint.setColor(-14144202);
                dashboardView2.paint.setStrokeWidth(dashboardView2.dp(0.7f));
                canvas.drawLine(f + dashboardView2.dp(60.0f), f9, f2 - dashboardView2.dp(14.0f), f9, dashboardView2.paint);
            }
            i2++;
            canvas2 = canvas;
            f6 = f2;
            f7 = f9;
            dashboardView = dashboardView2;
            dp4 = f8;
            f5 = f;
        }
        DashboardView dashboardView3 = dashboardView;
        dashboardView3.drawPager(canvas, f, f2, Math.min(f4 - dp3, f7 + dashboardView3.dp(5.0f)), dashboardView3.appListPage, max2);
    }

    private void drawWeekBars(Canvas canvas, float f, float f2, float f3, float f4) {
        char c;
        Iterator<Models.DayRecord> it = this.days.iterator();
        long j = 1;
        while (it.hasNext()) {
            j = Math.max(j, sumAppDuration(it.next()));
        }
        long max = Math.max(2L, ((j + HOUR_MS) - 1) / HOUR_MS);
        if ((max & 1) != 0) {
            max++;
        }
        long j2 = max;
        long j3 = j2 * HOUR_MS;
        float dp = f2 - dp(43.0f);
        float f5 = (dp - f) / 7.0f;
        float min = Math.min(dp(17.0f), f5 - dp(10.0f));
        this.paint.setStrokeWidth(dp(1.0f));
        this.paint.setColor(-11841964);
        canvas.drawLine(f, f3, dp, f3, this.paint);
        float f6 = f4 - f3;
        float f7 = f3 + (f6 / 2.0f);
        canvas.drawLine(f, f7, dp, f7, this.paint);
        canvas.drawLine(f, f4, dp, f4, this.paint);
        long j4 = 0;
        drawText(canvas, j2 + "시간", f2, f3 + dp(4.0f), 9.0f, MUTED, false, Paint.Align.RIGHT);
        Canvas canvas2 = canvas;
        drawText(canvas2, (j2 / 2) + "시간", f2, f7 + dp(4.0f), 9.0f, MUTED, false, Paint.Align.RIGHT);
        DashboardView dashboardView = this;
        int i = 0;
        while (i < 7) {
            float f8 = f + ((i + 0.5f) * f5);
            Models.DayRecord dayRecord = i < dashboardView.days.size() ? dashboardView.days.get(i) : null;
            float f9 = j3;
            float min2 = f4 - ((Math.min(dayRecord==null?0:sumAppDuration(dayRecord), j3) * f6) / f9);
            float f10 = f5 / 2.0f;
            long sumAppDuration = dayRecord == null ? j4 : sumAppDuration(dayRecord);
            dashboardView.weekBarRects[i].set(f8 - f10, f3 - dashboardView.dp(5.0f), f10 + f8, dashboardView.dp(29.0f) + f4);
            if (dayRecord != null && sumAppDuration > j4) {
                float f11 = min / 2.0f;
                RectF rectF = new RectF(f8 - f11, min2, f11 + f8, f4);
                Path path = new Path();
                path.addRoundRect(rectF, dashboardView.dp(7.0f), dashboardView.dp(7.0f), Path.Direction.CW);
                canvas2.save();
                canvas2.clipPath(path);
                int min3 = Math.min(3, dayRecord.totals.size());
                float f12 = f4;
                long j5 = j4;
                int i2 = 0;
                while (i2 < min3) {
                    Models.AppTotal appTotal = dayRecord.totals.get(i2);
                    int i3 = min3;
                    j5 += appTotal.duration;
                    dashboardView.paint.setColor(appTotal.app.color);
                    float max2 = Math.max(min2, f12 - ((appTotal.duration * f6) / f9));
                    canvas.drawRect(rectF.left, max2, rectF.right, f12, dashboardView.paint);
                    i2++;
                    f12 = max2;
                    min2 = min2;
                    min3 = i3;
                }
                float f13 = min2;
                long j6 = j4;
                if (Math.max(j6, sumAppDuration - j5) <= j6 || f12 <= f13) {
                    j4 = j6;
                    canvas2 = canvas;
                } else {
                    dashboardView.paint.setColor(-6445646);
                    j4 = j6;
                    canvas.drawRect(rectF.left, f13, rectF.right, f12, dashboardView.paint);
                    canvas2 = canvas;
                }
                canvas2.restore();
            }
            String format = dayRecord == null ? "-" : new SimpleDateFormat("E", Locale.KOREA).format(new Date(dayRecord.dayStart));
            if (i != dashboardView.selectedDay) {
                c = 0;
            } else {
                c = 0;
                dashboardView.drawRoundRect(canvas2, new RectF(f8 - dashboardView.dp(14.0f), dashboardView.dp(4.0f) + f4, dashboardView.dp(14.0f) + f8, dashboardView.dp(30.0f) + f4), dashboardView.dp(13.0f), -1841428);
            }
            dashboardView.drawText(canvas2, format, f8, f4 + dashboardView.dp(22.0f), 9.0f, i == dashboardView.selectedDay ? -15395044 : MUTED, true, Paint.Align.CENTER);
            i++;
            dashboardView = this;
            canvas2 = canvas;
        }
    }

    private void drawCompactAppRow(Canvas canvas, Models.AppTotal appTotal, float f, float f2, float f3, float f4) {
        float dp = dp(36.0f);
        float dp2 = f + dp(14.0f);
        drawAppIcon(canvas, appTotal.app, dp2, f3 + ((f4 - dp) / 2.0f), dp);
        float dp3 = dp2 + dp(48.0f);
        drawText(canvas, ellipsizeToWidth(appTotal.app.label,f2-dp3-dp(23)-textWidth(formatDuration(appTotal.duration),13),13), dp3, f3 + dp(23.0f), 13.0f, TEXT, true, Paint.Align.LEFT);
        drawText(canvas, formatDuration(appTotal.duration), f2 - dp(15.0f), f3 + dp(23.0f), 13.0f, BLUE, true, Paint.Align.RIGHT);
        drawText(canvas, ellipsizeToWidth(formatBlocks(Models.blocks(appTotal.sessions, Long.MIN_VALUE, Long.MAX_VALUE, Models.BLOCK_GAP)), (f2 - dp3) - dp(17.0f), 9.0f), dp3, f3 + dp(43.0f), 9.0f, MUTED, false, Paint.Align.LEFT);
    }

    private void drawPager(Canvas canvas, float f, float f2, float f3, int i, int i2) {
        if (i2 > 1) {
            this.previousPageRect.set(f, f3, dp(82.0f) + f, dp(34.0f) + f3);
            this.nextPageRect.set(f2 - dp(82.0f), f3, f2, dp(34.0f) + f3);
            RectF rectF = this.previousPageRect;
            float dp = dp(12.0f);
            int i3 = CARD_2;
            drawRoundRect(canvas, rectF, dp, i > 0 ? CARD_2 : -15723750);
            RectF rectF2 = this.nextPageRect;
            float dp2 = dp(12.0f);
            int i4 = i2 - 1;
            if (i >= i4) {
                i3 = -15723750;
            }
            drawRoundRect(canvas, rectF2, dp2, i3);
            drawText(canvas, "이전", this.previousPageRect.centerX(), dp(22.0f) + f3, 11.0f, i > 0 ? TEXT : SUBTLE, true, Paint.Align.CENTER);
            drawText(canvas, "다음", this.nextPageRect.centerX(), f3 + dp(22.0f), 11.0f, i < i4 ? TEXT : SUBTLE, true, Paint.Align.CENTER);
            drawText(canvas, (i + 1) + " / " + i2, (f + f2) / 2.0f, f3 + dp(22.0f), 10.0f, MUTED, false, Paint.Align.CENTER);
            return;
        }
        this.previousPageRect.setEmpty();
        this.nextPageRect.setEmpty();
    }

    private void drawBottomNavigation(Canvas canvas,float top,float height){
        paint.setColor(0xff10131b);canvas.drawRect(0,top,getWidth(),top+height,paint);
        paint.setColor(0xff2a3244);canvas.drawRect(dp(12.0f),top,getWidth()-dp(12.0f),top+dp(1.0f),paint);
        RectF[] rects={firstNavRect,fifthNavRect,secondNavRect,thirdNavRect,diaryNavRect};
        String[] labels={"시간대","하루","앱별","수면","일기"};
        float left=dp(12.0f),gap=dp(5.0f),width=(getWidth()-dp(24.0f)-gap*4)/5;
        for(int n=0;n<rects.length;n++){rects[n].set(left,top,left+width,top+height);left+=width+gap;drawBottomItem(canvas,rects[n],labels[n],(n==0&&page==0)||(n==2&&page==1),true);}
    }

    private void drawBottomItem(Canvas canvas,RectF rect,String label,boolean active,boolean unused){
        float left=rect.left,right=rect.right;
        RectF box=new RectF(left,rect.top+dp(6.0f),right,rect.top+dp(46.0f));
        if(active)drawRoundRect(canvas,box,dp(9.0f),0xffaaa1ff);
        paint.setStyle(Paint.Style.STROKE);paint.setColor(active?0xffaaa1ff:0xff2a3244);paint.setStrokeWidth(dp(1.0f));canvas.drawRoundRect(box,dp(9.0f),dp(9.0f),paint);paint.setStyle(Paint.Style.FILL);
        drawText(canvas,label,rect.centerX(),rect.top+dp(31.0f),14.0f,active?0xff141626:0xffeef0fa,active,Paint.Align.CENTER);
    }

    private void drawPermissionCard(Canvas canvas, float f, float f2, float f3, float f4) {
        drawRoundRect(canvas, new RectF(f, f3, f2, f4), dp(22.0f), CARD);
        drawText(canvas, "사용 정보 접근이 필요합니다", f + dp(20.0f), f3 + dp(42.0f), 19.0f, TEXT, true, Paint.Align.LEFT);
        drawMultiline(canvas, "Android 설정에서 ‘사용 흐름’을 허용하면 앱별 사용 시각을 읽을 수 있습니다. 사용 기록은 기기 안에서만 처리합니다.", f + dp(20.0f), f3 + dp(78.0f), (f2 - f) - dp(40.0f), 13.0f, MUTED, dp(21.0f));
        this.permissionRect.set(dp(20.0f) + f, f4 - dp(66.0f), f2 - dp(20.0f), f4 - dp(18.0f));
        drawRoundRect(canvas, this.permissionRect, dp(15.0f), BLUE);
        drawText(canvas, "사용 정보 접근 열기", this.permissionRect.centerX(), dp(5.0f) + this.permissionRect.centerY(), 14.0f, -16248802, true, Paint.Align.CENTER);
    }

    private void drawMessageCard(Canvas canvas, float f, float f2, float f3, float f4, String str, String str2, boolean z) {
        drawRoundRect(canvas, new RectF(f, f3, f2, f4), dp(22.0f), CARD);
        drawText(canvas, str, f + dp(20.0f), dp(42.0f) + f3, 18.0f, z ? -25431 : TEXT, true, Paint.Align.LEFT);
        drawMultiline(canvas, str2, f + dp(20.0f), f3 + dp(76.0f), (f2 - f) - dp(40.0f), 13.0f, MUTED, dp(21.0f));
    }

    private void drawCompactMetric(Canvas canvas, String str, String str2, float f, float f2) {
        drawText(canvas, str, f, f2, 9.0f, SUBTLE, true, Paint.Align.CENTER);
        drawText(canvas, str2, f, f2 + dp(26.0f), 15.0f, TEXT, true, Paint.Align.CENTER);
    }

    private void drawAppIcon(Canvas canvas, Models.AppMeta appMeta, float f, float f2, float f3) {
        RectF rectF = new RectF(f, f2, f + f3, f3 + f2);
        if (appMeta.icon != null && !appMeta.icon.isRecycled()) {
            canvas.drawBitmap(appMeta.icon, (Rect) null, rectF, this.paint);
        } else {
            drawRoundRect(canvas, rectF, dp(11.0f), appMeta.color);
            drawText(canvas, appMeta.label.isEmpty() ? "?" : appMeta.label.substring(0, 1), rectF.centerX(), rectF.centerY() + dp(6.0f), 16.0f, -1, true, Paint.Align.CENTER);
        }
    }

    private void drawRoundRect(Canvas canvas, RectF rectF, float f, int i) {
        this.paint.setStyle(Paint.Style.FILL);
        this.paint.setColor(i);
        canvas.drawRoundRect(rectF, f, f, this.paint);
    }

    private void drawText(Canvas canvas, String str, float f, float f2, float f3, int i, boolean z, Paint.Align align) {
        this.paint.setStyle(Paint.Style.FILL);
        this.paint.setColor(i);
        this.paint.setTextSize(sp(f3));
        this.paint.setTypeface(Typeface.create("sans", z ? 1 : 0));
        this.paint.setTextAlign(align);
        if (str == null) {
            str = "";
        }
        canvas.drawText(str, f, f2, this.paint);
    }

    private void drawMultiline(Canvas canvas, String str, float f, float f2, float f3, float f4, int i, float f5) {
        this.paint.setTextSize(sp(f4));
        this.paint.setTypeface(Typeface.create("sans", 0));
        this.paint.setTextAlign(Paint.Align.LEFT);
        this.paint.setColor(i);
        String[] split = str.split(" ");
        StringBuilder sb = new StringBuilder();
        for (String str2 : split) {
            if (this.paint.measureText(sb.length() == 0 ? str2 : String.valueOf(sb) + " " + str2) > f3 && sb.length() > 0) {
                canvas.drawText(sb.toString(), f, f2, this.paint);
                f2 += f5;
                sb.setLength(0);
                sb.append(str2);
            } else {
                if (sb.length() > 0) {
                    sb.append(' ');
                }
                sb.append(str2);
            }
        }
        if (sb.length() > 0) {
            canvas.drawText(sb.toString(), f, f2, this.paint);
        }
    }

    // spans는 확정 기록만 포함한다. {시작, 끝, 낮잠 여부, 기록 ID}
    static List<long[]> selectedSleeps(List<long[]> spans,long anchor,long cursor){
        List<long[]> result=new ArrayList<>();
        long left=Math.min(anchor,cursor), right=Math.max(anchor,cursor);
        for(long[] span:spans){
            if(span[2]!=0)continue;
            if((span[0]<=anchor && anchor<span[1]) || (span[0]<right && left<span[1]))
                result.add(span);
        }
        return result;
    }

    private final DaySwipe daySwipe=new DaySwipe();

    private void cancelGesture(){
        daySwipe.cancel();
        cancelErase();
        moved=true;
    }

    private void shiftDay(int step){
        if(step==0 || page!=0 || loading || grid==null || selectedDay>=days.size())return;
        long today=TaskStore.dayStart(System.currentTimeMillis());
        long current=days.get(selectedDay).dayStart;
        long target=DaySwipe.adjacent(current,step,today);
        if(target==current || target<=0)return;
        int index=selectedDay+step;
        if(index>=0 && index<days.size() && days.get(index).dayStart==target){
            selectedDay=index;
            appListPage=0;
            invalidate();
        }else{
            actions.loadUsageWindow(target,DaySwipe.windowEnd(target,step,today));
        }
    }

    private long pressTime, dragTime;
    private boolean erasing;
    private final Runnable beginErase = () -> {
        if (pressTime == 0 || moved || !isShown() || loading || grid == null) return;
        daySwipe.cancel();
        erasing = true;
        dragTime = pressTime;
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        invalidate();
    };

    private void cancelErase(){
        removeCallbacks(beginErase);
        if(erasing)invalidate();
        erasing=false;
        pressTime=dragTime=0;
    }

    private long touchTime(float x,float y,boolean start){
        if(page!=0 || grid==null || loading || selectedDay>=days.size())return 0;
        long offset=grid.offsetAt(x-timelineRect.left,y-timelineRect.top,!start);
        if(offset<0)return 0;
        long day=days.get(selectedDay).dayStart;
        long time=day+offset;
        if(!start)return time;
        for(long[] span:sleepSpans){
            if(span[2]!=0 || time<span[0] || time>=span[1])continue;
            // 앱으로 덮인 칸을 길게 눌러도 편집을 시작하지 않는다.
            int hour=grid.hourAt(x-timelineRect.left,y-timelineRect.top);
            long base=day+hour*HOUR_MS;
            Models.AppTotal[] slots=tenMinuteSlots(days.get(selectedDay),hour);
            for(int i=0;i<slots.length;i++)if(slots[i]!=null)
                for(long[] app:slotSpans(slots[i],base,i))if(app[0]<=time && time<app[1])return 0;
            return time;
        }
        return 0;
    }

    private void drawEraseHeader(Canvas canvas,float left,float top,float right){
        List<long[]> selected=selectedSleeps(sleepSpans,pressTime,dragTime);
        String title="수면 "+selected.size()+"건 전체 선택";
        if(selected.size()==1){
            long[] span=selected.get(0);
            title=timeFormat.format(new Date(span[0]))+" – "+timeFormat.format(new Date(span[1]))+"  ·  수면 전체 선택";
        }
        drawRoundRect(canvas,new RectF(left,top,right,top+dp(38)),dp(10),0xff542e42);
        drawText(canvas,title,(left+right)/2,top+dp(24),13,0xffffdeea,true,Paint.Align.CENTER);
    }

    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(!focus)cancelGesture();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float x=e.getX(),y=e.getY();
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                cancelErase();
                downX=x;downY=y;moved=false;
                daySwipe.start(page==0 && !loading && grid!=null && timelineRect.contains(x,y));
                pressTime=touchTime(x,y,true);
                if(pressTime!=0)postDelayed(beginErase,ViewConfiguration.getLongPressTimeout());
                break;
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_UP:
                if(distance(downX,downY,x,y)>touchSlop)moved=true;
                if(erasing){
                    long next=touchTime(x,y,false);
                    if(next!=0 && dragTime!=next){dragTime=next;invalidate();}
                    if(e.getActionMasked()==MotionEvent.ACTION_UP){
                        List<long[]> selected=selectedSleeps(sleepSpans,pressTime,dragTime);
                        cancelErase();
                        if(moved && next!=0 && !selected.isEmpty())actions.confirmSleepErase(selected);
                    }
                }else{
                    if(moved || e.getActionMasked()==MotionEvent.ACTION_UP)cancelErase();
                    daySwipe.move(x-downX,y-downY,touchSlop);
                    if(e.getActionMasked()==MotionEvent.ACTION_UP){
                        int step=daySwipe.finish(x-downX,y-downY,dp(1),touchSlop);
                        if(!moved)handleTap(downX,downY);
                        else if(step!=0)shiftDay(step);
                    }
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                cancelGesture();
                break;
        }
        return true;
    }

    private void handleTap(float f, float f2) {
        int i;
        if(blockRect.contains(f,f2)){actions.openBlockSettings();return;}
        if(historyRect.contains(f,f2)){
            actions.pickUsageDay(selectedDay<days.size()?days.get(selectedDay).dayStart:0);
            return;
        }
        if(page==1 && filterRect.contains(f,f2)){
            showAllApps=!showAllApps;
            appListPage=0;
            invalidate();
            return;
        }
        if(page==0 && axisSwitch.contains(f,f2)){
            compactAcross=!compactAcross;
            getContext().getSharedPreferences("settings",0).edit().putBoolean("hoursAcross",compactAcross).apply();
            invalidate();
            return;
        }
        if(this.fifthNavRect.contains(f,f2)){this.actions.openWebPage("report");return;}
        if(this.thirdNavRect.contains(f,f2)){this.actions.openWebPage("sleep");return;}
        if(this.diaryNavRect.contains(f,f2)){this.actions.openWebPage("diary");return;}
        if(this.page==0&&this.permissionGranted&&!this.loading&&this.sleepGapRect.contains(f,f2)&&selectedDay<days.size()){this.actions.showSleepCandidates(days.get(selectedDay).dayStart,gapStart,gapEnd);return;}
        if (this.refreshRect.contains(f, f2)) {
            this.actions.refreshData();
            return;
        }
        if (!this.permissionGranted && this.permissionRect.contains(f, f2)) {
            this.actions.openUsageAccessSettings();
            return;
        }
        if (this.firstNavRect.contains(f, f2)) {
            this.page = 0;
            invalidate();
            return;
        }
        if (this.secondNavRect.contains(f, f2)) {
            this.page = 1;
            this.appListPage = 0;
            invalidate();
            return;
        }
        for (int i2 = 0; i2 < this.dateRects.length; i2++) {
            if (this.dateRects[i2].contains(f, f2) && i2 < this.days.size()) {
                this.selectedDay = i2;
                this.appListPage = 0;
                invalidate();
                return;
            }
        }
        if (this.page == 1) {
            for (int i3 = 0; i3 < this.weekBarRects.length; i3++) {
                if (this.weekBarRects[i3].contains(f, f2) && i3 < this.days.size()) {
                    this.selectedDay = i3;
                    this.appListPage = 0;
                    invalidate();
                    return;
                }
            }
            if (this.selectedDay < this.days.size()) {
                i = Math.max(1, ((visibleApps(this.days.get(this.selectedDay)).size() + this.appsPerPage) - 1) / this.appsPerPage);
            } else {
                i = 1;
            }
            for (int row = 0; row < appRowRects.size(); row++) {
                if (appRowRects.get(row).contains(f, f2) && this.selectedDay < this.days.size()) {
                    this.actions.showAppSessions(appRowItems.get(row), this.days.get(this.selectedDay).dayStart);
                    return;
                }
            }
            if (this.previousPageRect.contains(f, f2) && this.appListPage > 0) {
                this.appListPage--;
                invalidate();
                return;
            } else if (this.nextPageRect.contains(f, f2) && this.appListPage < i - 1) {
                this.appListPage++;
                invalidate();
                return;
            }
        }
        if (this.page == 0 && this.timelineRect.contains(f, f2) && this.selectedDay < this.days.size()) {
            Models.DayRecord dayRecord = this.days.get(this.selectedDay);
            if(grid==null)return;
            int hour=grid.hourAt(f-timelineRect.left,f2-timelineRect.top);
            if(hour<0)return;
            long hourStart = dayRecord.dayStart + hour * HOUR_MS;
            // 막대에는 10분마다 최다 앱만 그리지만, 상세에는 그 시간의 사용을 모두 묶어서 보여 준다.
            List<Models.Session> inHour = new ArrayList<>();
            for (Models.Session session : dayRecord.sessions) {
                if (session.start < hourStart + HOUR_MS && session.end > hourStart) {
                    inHour.add(session);
                }
            }
            List<long[]> summary=new ArrayList<>();
            for(long[] span:sleepIn(sleepSpans,hourStart,hourStart+HOUR_MS)){
                long used=0;
                for(long[] u:sleepIn(phoneChecks,span[0],span[1]))used+=u[1]-u[0];
                summary.add(new long[]{span[0],span[1],span[2],used});
            }
            this.actions.showAppsAt(hourStart,inHour,summary);
        }
    }

    void setPage(int value){this.page=value==1?1:0;invalidate();}
    private long pendingDayStart=-1;
    // 데이터가 아직 없으면 다음 setData에서 이 날짜를 고른다.
    void selectDayStart(long dayStart){pendingDayStart=dayStart;for(int n=0;n<days.size();n++)if(days.get(n).dayStart==dayStart){selectedDay=n;appListPage=0;invalidate();return;}}
    boolean backToTimeline(){if(page!=0){page=0;invalidate();return true;}return false;}
    private List<long[]> sleepSpans=new ArrayList<>();
    private final List<long[]> phoneChecks=new ArrayList<>();
    void setSleepRecords(org.json.JSONArray records){
        sleepRecords=records;
        sleepSpans=new ArrayList<>();
        phoneChecks.clear();
        for(int n=0;n<records.length();n++){
            org.json.JSONObject r=records.optJSONObject(n);
            if(r==null || !"confirmed".equals(r.optString("state")) || r.optLong("end")<=r.optLong("start"))continue;
            sleepSpans.add(new long[]{r.optLong("start"),r.optLong("end"),"nap".equals(r.optString("kind"))?1:0,r.optLong("id")});
            org.json.JSONArray checks=r.optJSONArray("checks");
            if(checks==null)continue;
            for(int k=0;k<checks.length();k++){
                org.json.JSONObject u=checks.optJSONObject(k);
                if(u!=null)phoneChecks.add(new long[]{u.optLong("start"),u.optLong("end"),0});
            }
        }
        invalidate();
    }
    private boolean hasSleepRecord(long start,long end){for(int n=0;n<sleepRecords.length();n++){org.json.JSONObject r=sleepRecords.optJSONObject(n);if(r!=null&&"confirmed".equals(r.optString("state"))&&r.optLong("start")<end&&r.optLong("end")>start)return true;}return false;}
    private List<SleepLogic.Gap> unusedGaps=new ArrayList<>();
    void setUnusedGaps(List<SleepLogic.Gap> gaps){unusedGaps=gaps;invalidate();}
    // 선택한 날짜와 겹치는 4시간 이상 미사용 구간 중 가장 최근 것. 없으면 전날 마지막 사용 → 첫 사용.
    private List<SleepLogic.Gap> gapsFor(Models.DayRecord day){
        Calendar c=Calendar.getInstance();c.setTimeInMillis(day.dayStart);c.add(Calendar.DATE,1);long next=c.getTimeInMillis();
        List<SleepLogic.Gap> out=new ArrayList<>();for(SleepLogic.Gap g:unusedGaps)if(g.end>day.dayStart&&g.start<next)out.add(g);
        Collections.sort(out,new Comparator<SleepLogic.Gap>(){public int compare(SleepLogic.Gap a,SleepLogic.Gap b){return Long.compare(b.end,a.end);}});
        return out;
    }
    private long[] unusedGap(Models.DayRecord dayRecord){
        List<SleepLogic.Gap> gaps=gapsFor(dayRecord);if(!gaps.isEmpty())return new long[]{gaps.get(0).start,gaps.get(0).end};
        if(selectedDay>0&&selectedDay<days.size()){Models.DayRecord before=days.get(selectedDay-1);if(before.lastUse>0&&dayRecord.firstUse>before.lastUse)return new long[]{before.lastUse,dayRecord.firstUse};}
        return new long[]{-1,-1};
    }

    private String buildUnusedNote(Models.DayRecord dayRecord) {
        List<SleepLogic.Gap> gaps=gapsFor(dayRecord);
        if(!gaps.isEmpty()){SleepLogic.Gap g=gaps.get(0);return (g.checks.isEmpty()?"미사용  ":"수면 추정  ")+timeFormat.format(new Date(g.start))+" → "+timeFormat.format(new Date(g.end))+"  ·  "+formatDuration(g.sleepMs())+(gaps.size()>1?"  외 "+(gaps.size()-1)+"개":"");}
        if (this.selectedDay > 0 && this.selectedDay < this.days.size()) {
            Models.DayRecord dayRecord2 = this.days.get(this.selectedDay - 1);
            if (dayRecord2.lastUse > 0 && dayRecord.firstUse > dayRecord2.lastUse) {
                return "미사용  " + this.timeFormat.format(new Date(dayRecord2.lastUse)) + " → " + this.timeFormat.format(new Date(dayRecord.firstUse)) + "  ·  " + formatDuration(dayRecord.firstUse - dayRecord2.lastUse);
            }
        }
        return "미사용 구간  —";
    }

    private static List<Models.AppTotal> filteredApps(Models.DayRecord dayRecord) {
        List<Models.AppTotal> out=new ArrayList<Models.AppTotal>();for(Models.AppTotal a:dayRecord.totals)if(a.duration>=MIN_VISIBLE_APP)out.add(a);
        if(out.isEmpty()&&!dayRecord.totals.isEmpty())out.addAll(dayRecord.totals.subList(0,Math.min(3,dayRecord.totals.size())));return out;
    }

    private List<Models.AppTotal> visibleApps(Models.DayRecord day){
        return showAllApps?day.totals:filteredApps(day);
    }

    // "3번 · 14:03–14:21 · 22:10 +1": 10분 안에 다시 연 것은 한 번으로 센다.
    private String formatBlocks(List<Models.UseBlock> blocks) {
        StringBuilder sb = new StringBuilder().append(blocks.size()).append("번");
        int shown = Math.min(2, blocks.size());
        for (int i = 0; i < shown; i++) {
            Models.UseBlock block = blocks.get(i);
            String start = this.timeFormat.format(new Date(block.start)), end = this.timeFormat.format(new Date(block.end));
            sb.append(" · ").append(start.equals(end) ? start : start + "–" + end);
        }
        if (blocks.size() > shown) {
            sb.append(" +").append(blocks.size() - shown);
        }
        return sb.toString();
    }

    private String ellipsizeToWidth(String str, float f, float f2) {
        this.paint.setTextSize(sp(f2));
        this.paint.setTypeface(Typeface.create("sans", 0));
        if (this.paint.measureText(str) <= f) {
            return str;
        }
        while (str.length() > 1 && this.paint.measureText(str + "…") > f) {
            str = str.substring(0, str.length() - 1);
        }
        return str + "…";
    }

    private static String ellipsize(String str, int i) {
        if (str == null) {
            return "";
        }
        if (str.length() <= i) {
            return str;
        }
        return str.substring(0, Math.max(1, i - 1)) + "…";
    }

    private String valueTime(long j) {
        return j < 0 ? "—" : this.timeFormat.format(new Date(j));
    }

    private static long sumAppDuration(Models.DayRecord dayRecord) {
        Iterator<Models.AppTotal> it = dayRecord.totals.iterator();
        long j = 0;
        while (it.hasNext()) {
            j += it.next().duration;
        }
        return j;
    }

    private static String formatDuration(long j) {
        if (j <= 0) {
            return "0분";
        }
        long max = Math.max(1L, Math.round(j / 60000.0d));
        long j2 = max / 60;
        long j3 = max % 60;
        return j2 == 0 ? max + "분" : j3 == 0 ? j2 + "시간" : j2 + "시간 " + j3 + "분";
    }

    private float textWidth(String str, float f) {
        this.paint.setTextSize(sp(f));
        this.paint.setTypeface(Typeface.create("sans", 0));
        return this.paint.measureText(str);
    }

    private static float distance(float f, float f2, float f3, float f4) {
        float f5 = f3 - f;
        float f6 = f4 - f2;
        return (float) Math.sqrt((f5 * f5) + (f6 * f6));
    }

    private float dp(float f) {
        return f * getResources().getDisplayMetrics().density;
    }

    private float sp(float f) {
        return f * getResources().getDisplayMetrics().scaledDensity;
    }

    private static void setStartOfDay(Calendar calendar) {
        calendar.set(11, 0);
        calendar.set(12, 0);
        calendar.set(13, 0);
        calendar.set(14, 0);
    }
}
