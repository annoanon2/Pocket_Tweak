package dev.nova.deck;

import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Build;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * First-run and recovery flow: restricted settings, permissions, pairing, a button shortcut,
 * the optional PocketJDSP equalizer, the look (theme, transparency, sliders) and the starting
 * dashboard.
 */
final class SetupWizardView extends LinearLayout {
    interface Actions {
        void overlayPermission();
        void accessibilitySettings();
        void notificationPermission();
        void notificationSettings();
        void pairThisDevice();
        void pairAgain();
        void reconnect();
        void developerOptions();
        void aboutDevice();
        void appInfo();
        void beginShortcutCapture(SetupShortcutCapture.Listener listener);
        void endShortcutCapture();
        String savedShortcuts();
        void saveShortcut(String chord);
        void refresh();
        void next();
        void back();
        void finish();
        void installJamesDsp();
        void skipJamesDsp();
        /** Appearance chosen in the Look step (theme id, see-through, horizontal sliders). */
        void lookChosen(String themeId,boolean transparent,boolean horizontal);
        void presetChosen(String preset);
        boolean horizontalSliders();
        /** Asks the helper to switch PocketTweak's accessibility service on (no restricted-settings menu). */
        void grantAccess();
        void openJamesDsp();
        /** The features ticked in setup. */
        java.util.Set<String> features();
        void featuresChosen(java.util.Set<String> features);
    }

    static final int WELCOME=0,PERMISSIONS=1,PAIRING=2,RESTRICTED=3,SHORTCUT=4,EQUALIZER=5,LOOK=6,PROFILE=7,FEATURES=8;

    private final int BG=ControlStyle.BACKGROUND, SURFACE=ControlStyle.SURFACE, ELEVATED=ControlStyle.ELEVATED;
    /** The same card colour as in Settings. */
    private final int CARD=ThemePalette.blend(ControlStyle.BACKGROUND,ControlStyle.SURFACE,.75f);
    private final int TEXT=ControlStyle.TEXT, MUTED=ControlStyle.MUTED, ACCENT=ControlStyle.TEXT, WARNING=ControlStyle.RED_TEXT;
    private final Actions actions;
    private final LinearLayout page,header,bars,body,footer;
    /** The RP5's own screen is 411 dp high: the feature page then drops its header and tightens its rows, so all of it fits. */
    private boolean low(){return getResources().getConfiguration().screenHeightDp<480&&pinned();}
    private final LinearLayout statusRows;
    static final float MARK_DP=31;
    final ImageView mark;
    private final TextView stepLabel,title,description,feedback,primary;
    private final Button backButton,selectAll;
    static final int STEPS=9;
    private final java.util.Set<String> expandedWhy=new java.util.HashSet<>();
    private final View[] progress=new View[STEPS];
    private int step;
    private boolean busy;
    private boolean restrictedHelpExpanded;
    private boolean pairAgainHelpExpanded;
    private boolean pairingPortHelpExpanded;
    private boolean usbRescueExpanded;
    private boolean recordingShortcut;
    private String captureMessage="";
    private final TreeSet<Integer> heldShortcutKeys=new TreeSet<>();
    private final TreeSet<Integer> candidateShortcutKeys=new TreeSet<>();
    private SetupReadiness.Status status;
    private static final float PREVIEW_WEIGHT=.46f;
    private android.widget.FrameLayout previewPane;
    private ScrollView scroll;
    private int renderedStep=-1,pendingScroll=-1,position=-1;
    /** Where this step sits in the current order (it depends on whether a second screen is connected). */
    void setPosition(int value,int total){position=value;steps=Math.max(1,Math.min(STEPS,total));}
    private int steps=STEPS;
    private boolean lastStep(){return position>=steps-1;}

    SetupWizardView(Context context,Actions actions){
        super(context);this.actions=actions;setOrientation(VERTICAL);setBackgroundColor(BG);
        int pad=dp(24);setPadding(pad,dp(18),pad,dp(18));
        header=new LinearLayout(context);header.setGravity(Gravity.CENTER_VERTICAL);addView(header,new LayoutParams(-1,dp(48)));
        mark=new ImageView(context);mark.setContentDescription("Pocket_Tweak");
        if(ControlStyle.light()){mark.setImageResource(R.drawable.ic_mark);header.addView(mark,new LayoutParams(dp(30),dp(30)));}
        else{
            // The bare P_, as the start animation leaves it. Its glow reaches past the header's edges.
            mark.setImageResource(R.drawable.setup_mark);float glow=MARK_DP*.3f;
            LayoutParams markParams=new LayoutParams(dp(MARK_DP*StartAnimation.MARK_W/StartAnimation.MARK_H+2*glow),dp(MARK_DP+2*glow));markParams.leftMargin=markParams.rightMargin=-dp(glow);markParams.topMargin=markParams.bottomMargin=-dp(glow);
            header.addView(mark,markParams);header.setClipChildren(false);header.setClipToPadding(false);setClipChildren(false);setClipToPadding(false);
        }
        TextView brand=text("Pocket_Tweak",18,TEXT,true);brand.setTypeface(ControlStyle.dot(context));brand.setAllCaps(true);brand.setGravity(Gravity.CENTER_VERTICAL);brand.setLetterSpacing(.02f);LinearLayout.LayoutParams brandParams=new LayoutParams(0,-1,1);brandParams.leftMargin=dp(10);header.addView(brand,brandParams);
        stepLabel=text("STEP 1 OF "+STEPS,11,MUTED,true);stepLabel.setLetterSpacing(.1f);header.addView(stepLabel,new LayoutParams(-2,-2));
        bars=new LinearLayout(context);bars.setOrientation(HORIZONTAL);LayoutParams barsParams=new LayoutParams(-1,dp(3));barsParams.topMargin=dp(14);addView(bars,barsParams);
        for(int i=0;i<STEPS;i++){View bar=new View(context);GradientDrawable shape=new GradientDrawable();shape.setColor(SURFACE);shape.setCornerRadius(dp(2));bar.setBackground(shape);LayoutParams lp=new LayoutParams(0,-1,1);if(i>0)lp.leftMargin=dp(6);bars.addView(bar,lp);progress[i]=bar;}
        body=new LinearLayout(context);body.setOrientation(HORIZONTAL);LayoutParams bodyParams=new LayoutParams(-1,0,1);bodyParams.topMargin=dp(18);addView(body,bodyParams);
        // Look and dashboard steps pin their preview here, beside the choices, so it stays in view.
        previewPane=new android.widget.FrameLayout(context);previewPane.setVisibility(GONE);LayoutParams paneParams=new LayoutParams(0,-1,PREVIEW_WEIGHT);paneParams.rightMargin=dp(16);body.addView(previewPane,paneParams);
        scroll=new ScrollView(context);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);body.addView(scroll,new LayoutParams(0,-1,1f-PREVIEW_WEIGHT));
        page=new LinearLayout(context);page.setOrientation(VERTICAL);page.setPadding(0,0,0,dp(12));scroll.addView(page,new ScrollView.LayoutParams(-1,-2));
        title=text("",24,TEXT,true);title.setTypeface(ControlStyle.dot(context));title.setAllCaps(true);title.setLetterSpacing(.02f);LinearLayout heading=new LinearLayout(context);heading.setGravity(Gravity.CENTER_VERTICAL);page.addView(heading,new LayoutParams(-1,-2));heading.addView(title,new LayoutParams(0,-2,1));
        selectAll=button("Select all",false);GradientDrawable line=round(BG,22);line.setStroke(dp(1),MUTED);selectAll.setBackground(focusRing(line));heading.addView(selectAll,new LayoutParams(dp(112),dp(40)));
        description=text("",14,MUTED,false);description.setPadding(0,dp(8),0,dp(12));description.setLineSpacing(dp(2),1f);page.addView(description,new LayoutParams(-1,-2));
        statusRows=new LinearLayout(context);statusRows.setOrientation(VERTICAL);page.addView(statusRows,new LayoutParams(-1,-2));page.setClipChildren(false);
        feedback=text("",13,WARNING,false);feedback.setPadding(0,dp(8),0,0);feedback.setLineSpacing(dp(2),1f);feedback.setVisibility(GONE);page.addView(feedback,new LayoutParams(-1,-2));
        footer=new LinearLayout(context);footer.setGravity(Gravity.CENTER_VERTICAL);LayoutParams footerParams=new LayoutParams(-1,dp(52));footerParams.topMargin=dp(14);addView(footer,footerParams);
        backButton=button("Back",false);footer.addView(backButton,new LayoutParams(dp(92),dp(48)));backButton.setOnClickListener(v->actions.back());
        primary=button("Continue",true);LayoutParams primaryParams=new LayoutParams(0,dp(48),1);primaryParams.leftMargin=dp(10);footer.addView(primary,primaryParams);primary.setOnClickListener(v->primaryAction());
        render(null,0,"",false);
    }

    void render(SetupReadiness.Status next,int currentStep,String message,boolean operationBusy){
        status=next;step=Math.max(0,Math.min(STEPS-1,currentStep));busy=operationBusy;
        if(step!=EQUALIZER)eqSkipLockUntil=0;
        backButton.setVisibility(position<=0?GONE:VISIBLE);((LayoutParams)primary.getLayoutParams()).leftMargin=dp(position<=0?0:10);
        int shown=position<0?step:position;
        stepLabel.setText("STEP "+(shown+1)+" OF "+steps);for(int i=0;i<STEPS;i++){progress[i].setVisibility(i<steps?VISIBLE:GONE);GradientDrawable shape=new GradientDrawable();shape.setColor(i<=shown?ACCENT:SURFACE);shape.setCornerRadius(dp(2));progress[i].setBackground(shape);}
        // The feature page shows everything at once, so it uses the room of the progress bar too.
        boolean compact=step==FEATURES,low=compact&&low(),tight=step==WELCOME&&low(); // tight: the three welcome cards fit without scrolling
        bars.setVisibility(compact?GONE:VISIBLE);header.setVisibility(low?GONE:VISIBLE);setPadding(dp(24),dp(low||tight?12:18),dp(24),dp(low||tight?12:18));((LayoutParams)bars.getLayoutParams()).topMargin=dp(tight?6:14);title.setTextSize(low?21:24);
        header.getLayoutParams().height=dp(compact||tight?34:48);((LayoutParams)body.getLayoutParams()).topMargin=dp(low?0:compact||tight?12:18);page.setPadding(0,0,0,compact||tight?0:dp(12));
        description.setPadding(0,dp(compact?low?0:2:tight?2:8),0,dp(low||tight?8:12));description.setTextSize(low?12:tight?13:14);((LayoutParams)footer.getLayoutParams()).topMargin=dp(low||tight?8:14);footer.getLayoutParams().height=dp(low||tight?46:52);
        LayoutParams rowsParams=(LayoutParams)statusRows.getLayoutParams();rowsParams.height=compact?0:-2;rowsParams.weight=compact?1:0;statusRows.requestLayout();
        // Keep the scroll position when the same step re-renders (choices, Why… toggles, theme changes).
        int keepScroll=pendingScroll>=0?pendingScroll:renderedStep==step?scroll.getScrollY():0;pendingScroll=-1;renderedStep=step;
        selectAll.setVisibility(GONE);statusRows.removeAllViews();previewPane.removeAllViews();previewPane.setVisibility((step==LOOK||step==PROFILE)&&pinned()?VISIBLE:GONE);
        switch(step){
            case WELCOME:renderWelcome();break;
            case FEATURES:renderFeatures();break;
            case RESTRICTED:renderRestricted();break;
            case PERMISSIONS:renderPermissions();break;
            case PAIRING:renderPairing();break;
            case SHORTCUT:renderShortcut();break;
            case EQUALIZER:renderEqualizer();break;
            case LOOK:renderLook();break;
            default:renderProfile();break;
        }
        feedback.setText(message==null?"":message);feedback.setVisibility(message==null||message.isEmpty()?GONE:VISIBLE);
        primary.setEnabled(!busy&&primaryEnabled());primary.setAlpha(primary.isEnabled()?1f:.55f);primary.setText(primaryTitle());
        Fonts.apply(this);
        if(keepScroll>0)scroll.post(()->scroll.scrollTo(0,keepScroll));else scroll.scrollTo(0,0);
    }

    int scrollPosition(){return scroll.getScrollY();}
    /** A rebuilt wizard (new theme) opens at the old one's scroll position. */
    void restoreScroll(int y){pendingScroll=Math.max(0,y);}

    void stopCapture(){stopShortcutCapture();}

    private void renderWelcome(){
        title.setText("Welcome to Pocket_Tweak");
        description.setText("An open-source, all-in-one set of tweaks for Retroid handhelds: a dashboard over your games, brightness and audio for each screen, LED effects, an equalizer and more.");
        row("1 · Choose","Pick what you want to use: everything, or just one thing.","",false,null,null);
        row("2 · Set up","Only the steps your choice needs. LEDs, charging and colour need none.","",false,null,null);
        row("3 · Make it yours","Theme, dashboard and button shortcut.","",false,null,null);
        TextView note=text("Everything runs on this device. No account, no data collection.",12.5f,MUTED,false);note.setPadding(dp(4),dp(10),dp(4),0);statusRows.addView(note,new LayoutParams(-1,-2));
        if(!DeviceCheck.isRetroidPocket5()){
            // Only tested on the RP5: say so up front on any other handheld.
            TextView warning=text("Heads up: Pocket_Tweak has only been tested on the Retroid Pocket 5. On this device ("+DeviceCheck.name()+") some features may not work as intended.",12.5f,ACCENT,true);
            warning.setPadding(dp(14),dp(10),dp(14),dp(10));GradientDrawable box=new GradientDrawable();box.setColor(SURFACE);box.setCornerRadius(dp(16));warning.setBackground(box);
            LayoutParams warningParams=new LayoutParams(-1,-2);warningParams.topMargin=dp(10);statusRows.addView(warning,warningParams);
        }
    }

    /** What do you want to use? Everything is ticked at first, so Continue alone gives the full app. */
    private void renderFeatures(){
        title.setText("What do you want to use?");
        description.setText(low()?stepLabel.getText().toString().replace("STEP","Step").replace("OF","of")+" · You can change this any time in Settings.":"You can change this any time in Settings.");
        java.util.Set<String> chosen=new java.util.LinkedHashSet<>(actions.features());
        boolean all=chosen.size()==Features.ALL.size();
        selectAll.setText(all?"Clear all":"Select all");selectAll.setVisibility(VISIBLE);
        selectAll.setOnClickListener(v->actions.featuresChosen(all?new java.util.LinkedHashSet<>():new java.util.LinkedHashSet<>(Features.ALL)));
        boolean wide=pinned();
        LinearLayout columns=new LinearLayout(getContext());columns.setOrientation(wide?HORIZONTAL:VERTICAL);SettingsCards.letGlowOut(columns);statusRows.addView(columns,new LayoutParams(-1,0,1));
        LinearLayout list=new LinearLayout(getContext());list.setOrientation(VERTICAL);list.setBackground(round(CARD,20));list.setClipToOutline(true);
        for(String id:Features.ALL){
            Runnable toggle=()->{if(!chosen.remove(id))chosen.add(id);actions.featuresChosen(chosen);};
            if(Features.DASHBOARD.equals(id)){dashboardCard(columns,wide,chosen.contains(id),toggle);continue;}
            if(list.getChildCount()>0){View line=new View(getContext());line.setBackgroundColor(ControlStyle.DIVIDER);list.addView(line,new LayoutParams(-1,Math.max(1,dp(1))));}
            LinearLayout row=new LinearLayout(getContext());row.setMinimumHeight(dp(low()?46:54));pick(row,row,id,chosen.contains(id),toggle);
            row.setBackground(rowStates(0));list.addView(row,wide?new LayoutParams(-1,0,1):new LayoutParams(-1,dp(64)));
        }
        LayoutParams listParams=wide?new LayoutParams(0,-1,1f-dashWeight()):new LayoutParams(-1,-2);if(wide)listParams.leftMargin=dp(14);else listParams.topMargin=dp(12);columns.addView(list,listParams);
        switched=null;
    }
    /** How much of a wide setup page the Pocket_Dash card takes. */
    private int pictureHeight(){return low()?700:DashboardPicture.HEIGHT_DP;}
    private float dashWeight(){return low()?.42f:.48f;}
    /** The picture of the dashboard, kept while the page redraws after each tap. */
    private ImageView dashPicture;
    /** Pocket_Dash as a large card: what it looks like, with its switch below. */
    private void dashboardCard(LinearLayout columns,boolean wide,boolean on,Runnable toggle){
        LinearLayout card=new LinearLayout(getContext());card.setOrientation(VERTICAL);card.setBackground(round(CARD,20));card.setClipToOutline(true);
        GradientDrawable edge=round(0,20),focus=round(0,20);edge.setStroke(Math.max(1,dp(1)),on?ControlStyle.MUTED:ControlStyle.DIVIDER);focus.setStroke(dp(2),ControlStyle.RED);
        android.graphics.drawable.StateListDrawable frame=new android.graphics.drawable.StateListDrawable();frame.addState(new int[]{android.R.attr.state_focused},focus);frame.addState(new int[]{},edge);card.setForeground(frame);
        int page=getResources().getDisplayMetrics().widthPixels-dp(48),width=wide?Math.round((page-dp(14))*dashWeight()):page;
        if(dashPicture==null)dashPicture=DashboardPicture.view(getContext(),width,pictureHeight());
        if(dashPicture.getParent()!=null)((android.view.ViewGroup)dashPicture.getParent()).removeView(dashPicture);
        // The picture takes the room that is left and is cut off at the bottom, never squeezed.
        android.widget.FrameLayout window=new android.widget.FrameLayout(getContext()){
            @Override protected void onMeasure(int w,int h){super.onMeasure(w,MeasureSpec.getMode(h)==MeasureSpec.EXACTLY?h:MeasureSpec.makeMeasureSpec(dp(low()?90:150),MeasureSpec.EXACTLY));}
        };
        window.addView(dashPicture,new android.widget.FrameLayout.LayoutParams(-1,Math.round(width*pictureHeight()/(float)DashboardPicture.WIDTH_DP),Gravity.TOP));
        card.addView(window,wide?new LayoutParams(-1,0,1):new LayoutParams(-1,dp(170)));
        LinearLayout row=new LinearLayout(getContext());card.addView(row,new LayoutParams(-1,dp(low()?64:84)));
        pick(card,row,Features.DASHBOARD,on,toggle);
        columns.addView(card,wide?new LayoutParams(0,-1,dashWeight()):new LayoutParams(-1,-2));
    }
    private android.graphics.drawable.Drawable rowStates(int normal){
        GradientDrawable focused=round(ELEVATED,20);focused.setStroke(dp(2),ControlStyle.RED);
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();states.addState(new int[]{android.R.attr.state_focused},focused);states.addState(new int[]{android.R.attr.state_pressed},round(ELEVATED,20));states.addState(new int[]{},round(normal,20));return states;
    }
    /** The feature that was just switched: its light fades in after the page is drawn again. */
    private String switched;
    /** Fills a row with light, icon, name, a short line and a switch. {@code target} is what is tapped: the row, or the card around it. */
    private void pick(LinearLayout target,LinearLayout row,String feature,boolean on,Runnable toggle){
        boolean big=Features.DASHBOARD.equals(feature);String name=Features.title(feature),detail=low()?Features.shortLine(feature):Features.setupLine(feature);boolean low=low();
        row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(7),0,dp(8),0);SettingsCards.letGlowOut(row);
        boolean fresh=on&&feature.equals(switched);
        LampStrip light=new LampStrip(getContext(),name,on&&!fresh);if(fresh)light.set(true);row.addView(light,new LayoutParams(dp(LampStrip.COLUMN_DP),dp(low?38:big?50:44)));
        ImageView picture=new ImageView(getContext());picture.setImageDrawable(new FeatureIcon(feature));int size=dp(low?38:big?50:44);LayoutParams pictureParams=new LayoutParams(size,size);pictureParams.rightMargin=dp(12);row.addView(picture,pictureParams);
        LinearLayout copy=new LinearLayout(getContext());copy.setOrientation(VERTICAL);row.addView(copy,new LayoutParams(0,-2,1));
        String label=Features.label(feature),plain=low&&big?"":" – "+(big?"Dashboard":low&&Features.SYSTEM.equals(feature)?"Performance":Features.plain(feature));
        android.text.SpannableString words=new android.text.SpannableString(label+plain);words.setSpan(new android.text.style.RelativeSizeSpan(low?.8f:big?.74f:.82f),label.length(),words.length(),0);words.setSpan(new android.text.style.ForegroundColorSpan(ThemePalette.blend(TEXT,MUTED,.55f)),label.length(),words.length(),0);
        TextView heading=text("",low?14.5f:big?17.5f:15.5f,TEXT,true);heading.setText(words);heading.setSingleLine(true);heading.setEllipsize(android.text.TextUtils.TruncateAt.END);copy.addView(heading,new LayoutParams(-1,-2));
        TextView sub=text(detail,low?11.5f:big?13:12.5f,MUTED,false);sub.setPadding(0,dp(low?1:4),dp(6),0);sub.setMaxLines(low?1:2);copy.addView(sub,new LayoutParams(-1,-2));
        android.widget.Switch state=new android.widget.Switch(getContext());state.setChecked(on);state.setClickable(false);state.setFocusable(false);state.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        state.setThumbTintList(tint(TEXT,MUTED));state.setTrackTintList(tint(TEXT,ControlStyle.OUTLINE));GlowSwitch.on(state,TEXT);row.addView(state,new LayoutParams(-2,-2));
        target.setFocusable(true);target.setClickable(true);target.setTag(name);target.setContentDescription((on?"On, ":"Off, ")+name+". "+detail);
        target.setOnClickListener(v->{boolean hadFocus=target.isFocused();switched=feature;toggle.run();View again=statusRows.findViewWithTag(name);if(hadFocus&&again!=null)again.requestFocus();});
    }
    private android.graphics.drawable.Drawable focusRing(GradientDrawable normal){
        GradientDrawable focused=round(ELEVATED,22);focused.setStroke(dp(2),ControlStyle.RED);
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();states.addState(new int[]{android.R.attr.state_focused},focused);states.addState(new int[]{},normal);return states;
    }
    private static android.content.res.ColorStateList tint(int checked,int normal){return new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{checked,normal});}

    private void renderPermissions(){
        title.setText("Give Pocket_Tweak access");
        description.setText("Display over other apps lets the dashboard float above your game. Notifications carry the pairing code box and short hints while setup sends you into Android Settings.");
        boolean overlay=status!=null&&status.overlayAllowed;
        boolean notifications=status!=null&&status.notificationsPermissionGranted;
        row("Display over other apps","Lets the dashboard appear above games and other apps.",overlay?"Allowed":"Required",overlay,overlay?null:"Open",overlay?null:()->actions.overlayPermission());
        row("Notifications","For the pairing code box and setup hints.",notifications?"Allowed":"Required",notifications,notifications?null:"Allow",notifications?null:()->actions.notificationPermission());
        why("Why does Pocket_Tweak need these?","Display over other apps is what lets the dashboard float above your game on either screen. Notifications let you type the Wireless debugging pairing code without leaving Android Settings, and show what to tap next while setup sends you there. Pocket_Tweak doesn't post ads or reminders.");
    }

    /**
     * Accessibility: once paired, the helper (Android's shell) switches it on directly, which skips
     * Android 13's restricted-settings lock for sideloaded apps. The manual route stays as a fallback.
     */
    private boolean waiting;
    /** The helper is switching accessibility on: nothing to tap for a few seconds. */
    void waitForAccess(boolean on){waiting=on;}
    private void renderWaiting(){
        title.setText("Please wait");
        description.setText("Pocket_Tweak is switching accessibility on by itself. This takes a few seconds. You don't need to tap anything.");
        LinearLayout card=new LinearLayout(getContext());card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(20),0,dp(20),0);card.setBackground(round(SURFACE,20));
        android.widget.ProgressBar turning=new android.widget.ProgressBar(getContext());turning.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ControlStyle.RED));card.addView(turning,new LayoutParams(dp(52),dp(52)));
        TextView words=text("Turning on accessibility…",19,TEXT,true);LayoutParams wordParams=new LayoutParams(0,-2,1);wordParams.leftMargin=dp(18);card.addView(words,wordParams);
        LayoutParams params=new LayoutParams(-1,dp(112));params.topMargin=dp(12);statusRows.addView(card,params);
    }
    private boolean byHand;
    /** The same card as while waiting, now with a tick. */
    private void renderConnected(){
        title.setText("Connected");
        description.setText("Accessibility is on. Pocket_Tweak can now catch your button shortcut and stay above Android's status bar.");
        LinearLayout card=new LinearLayout(getContext());card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(20),0,dp(20),0);card.setBackground(round(SURFACE,20));
        card.addView(new Tick(getContext(),!tickShown),new LayoutParams(dp(52),dp(52)));tickShown=true;
        TextView words=text("Accessibility is connected",19,TEXT,true);LayoutParams wordParams=new LayoutParams(0,-2,1);wordParams.leftMargin=dp(18);card.addView(words,wordParams);
        LayoutParams params=new LayoutParams(-1,dp(112));params.topMargin=dp(12);statusRows.addView(card,params);
        TextView manual=text("Not working? Set it up by hand",11.5f,MUTED,false);manual.setAlpha(.7f);manual.setGravity(Gravity.CENTER);manual.setPadding(dp(8),dp(12),dp(8),dp(12));manual.setFocusable(true);manual.setClickable(true);
        manual.setOnClickListener(v->{byHand=true;restrictedHelpExpanded=true;render(status,step,"",busy);});
        LayoutParams small=new LayoutParams(-2,-2);small.gravity=Gravity.CENTER_HORIZONTAL;small.topMargin=dp(6);statusRows.addView(manual,small);
    }
    private boolean tickShown;
    /** A white disc with a tick that draws itself once. */
    private static final class Tick extends View{
        private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);private final android.graphics.Path path=new android.graphics.Path();private float share=1;
        Tick(Context context,boolean draw){
            super(context);if(!draw||!android.animation.ValueAnimator.areAnimatorsEnabled())return;
            share=0;android.animation.ValueAnimator grow=android.animation.ValueAnimator.ofFloat(0,1);grow.setDuration(420);grow.setStartDelay(80);grow.addUpdateListener(a->{share=(Float)a.getAnimatedValue();invalidate();});grow.start();
        }
        @Override protected void onDraw(android.graphics.Canvas canvas){
            float w=getWidth(),s=w/52f;paint.setStyle(android.graphics.Paint.Style.FILL);paint.setColor(ControlStyle.INVERSE);canvas.drawCircle(w/2,w/2,22*s*Math.min(1,.6f+share),paint);
            path.reset();path.moveTo(16*s,27*s);path.lineTo(23*s,34*s);path.lineTo(37*s,19*s);
            android.graphics.PathMeasure length=new android.graphics.PathMeasure(path,false);android.graphics.Path part=new android.graphics.Path();length.getSegment(0,length.getLength()*share,part,true);
            paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(4*s);paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);paint.setColor(ControlStyle.ON_INVERSE);canvas.drawPath(part,paint);
        }
    }
    private void renderRestricted(){
        if(waiting){renderWaiting();return;}
        boolean bound=status!=null&&status.accessibilityBound,enabled=status!=null&&status.accessibilityEnabled;
        if(bound&&!byHand){renderConnected();return;}
        boolean live=status!=null&&status.liveHelperReady;
        title.setText("Turn on accessibility");
        description.setText(bound?"Accessibility is on. Pocket_Tweak can now catch your button shortcut and stay above Android's status bar."
            :enabled?"Accessibility is switched on; waiting for Pocket_Tweak's service to connect."
            :live?"Pocket_Tweak's helper can switch its accessibility service on for you, so you don't need Android's restricted-settings menu. Tap Turn on."
            :"Turn this on by hand with the steps below. It lets your button shortcut open the dashboard.");
        row("Accessibility service",bound?"Connected.":"Catches your button shortcut and keeps the dashboard above the status bar.",bound?"Connected":enabled?"Connecting":"Required",bound,
            bound||enabled?null:live?"Turn on":"Open",bound||enabled?null:live?()->actions.grantAccess():()->actions.accessibilitySettings());
        if(!bound||byHand){
            boolean expanded=restrictedHelpExpanded||!live;
            TextView manual=text((expanded?"▾ ":"▸ ")+(live?"Turn it on by hand instead":"Turn it on by hand"),13,ACCENT,true);manual.setPadding(dp(4),dp(10),dp(4),dp(8));manual.setFocusable(true);manual.setClickable(true);
            statusRows.addView(manual,new LayoutParams(-1,-2));manual.setOnClickListener(v->{restrictedHelpExpanded=!restrictedHelpExpanded;render(status,step,"",busy);});
            if(expanded){
                TextView steps=text("1. Tap Open App info.\n2. Tap ⋮ (top right) → Allow restricted settings → confirm, then press Back once.\n3. Tap Open Accessibility and switch Pocket_Tweak on.\n\nNo Allow restricted settings in the ⋮ menu? Android only shows it after blocking the service once: open Accessibility, try to switch Pocket_Tweak on, then come back to App info.",12.5f,MUTED,false);
                steps.setLineSpacing(dp(2),1f);steps.setPadding(dp(18),0,dp(4),dp(4));statusRows.addView(steps,new LayoutParams(-1,-2));
                smallAction("Open App info",()->actions.appInfo());
                smallAction("Open Accessibility",()->actions.accessibilitySettings());
            }
        }
        why("What is accessibility used for?","Three things: it listens for your dashboard button shortcut (only button presses, never typing), it lets the dashboard sit above Android's status bar and notification shade on both screens, and it shows the pairing keypad over Android Settings. Pocket_Tweak's service is set up so it cannot read the screen, text or anything inside other apps.");
        why("What is wireless debugging used for?","It starts Pocket_Tweak's helper with Android's shell rights. Those unlock what normal apps can't change: brightness and colour per screen, refresh rate, moving apps between screens, per-app volume, LED control, charge limits and performance profiles, and switching this accessibility service on for you. It pairs only with this device, and Wi-Fi can be off afterwards.");
        why("Why is this safe?","Restricted settings is Android's lock against sideloaded apps misusing accessibility. Pocket_Tweak only uses it for the shortcut and the dashboard window. The helper has the same rights as Android's developer shell (adb): it cannot read other apps' private data, cannot root the device, and only accepts commands from Pocket_Tweak, signed with a key created on this device. Neither sends anything off the device. You can switch the service off in Accessibility or turn off Wireless debugging at any time, and uninstalling Pocket_Tweak removes both.");
    }

    /** An expandable "Why…?" question with a short, plain answer. */
    private void why(String question,String answer){
        boolean open=expandedWhy.contains(question);
        TextView ask=text((open?"▾ ":"▸ ")+question,13,ACCENT,true);ask.setPadding(dp(4),dp(10),dp(4),dp(8));ask.setFocusable(true);ask.setClickable(true);
        statusRows.addView(ask,new LayoutParams(-1,-2));
        ask.setOnClickListener(v->{if(!expandedWhy.remove(question))expandedWhy.add(question);render(status,step,"",busy);});
        if(open){TextView body=text(answer,12.5f,MUTED,false);body.setLineSpacing(dp(2),1f);body.setPadding(dp(18),0,dp(4),dp(8));statusRows.addView(body,new LayoutParams(-1,-2));}
    }

    private void renderPairing(){
        boolean paired=status!=null&&status.paired;
        boolean live=paired&&status.liveHelperReady;
        title.setText(live?"Device connected":paired?"Reconnect this device":"Connect this device");
        description.setText(paired?
            "Pocket_Tweak has saved this device’s pairing. Reconnect when Wireless debugging is available; no new pairing code is needed.":
            "1. Tap Start pairing to open Developer options.\n2. Turn on Wireless debugging, then tap Pair device with pairing code.\n3. Keep that dialog open and type its code on the Pocket_Tweak keypad, or, if no keypad appears, reply to the Pocket_Tweak notification with it. Pocket_Tweak then turns on USB debugging automatically.");
        row("Device pairing",paired?"Saved on this device":"Not paired yet",paired?"Saved":"Required",paired,null,()->{});
        if(paired){
            row("System controls",live?"Connected":"Waiting for system controls",live?"Connected":"Waiting",live,null,null);
            if(!status.usbDebuggingEnabled){
                row("USB debugging","Pocket_Tweak keeps USB debugging on after pairing. No cable is needed, and Wi-Fi may be off.","Needed",false,"Enable",()->actions.reconnect());
                smallAction("Open Developer options",()->actions.developerOptions());
            }else row("USB debugging","Stays on after pairing. No cable is needed, and Wi-Fi may be off.","On",true,null,null);
            if(!live){smallAction("Open Developer options",()->actions.developerOptions());pairAgainHelp(status);}
        }else{
            boolean devOptions=developerOptionsEnabled();
            if(!devOptions){
                TextView help=text("1. Open About phone/device → Build number and tap it seven times.\n2. Return here and tap Start pairing.",12,MUTED,false);
                help.setLineSpacing(dp(2),1f);help.setPadding(dp(2),dp(2),dp(2),dp(6));statusRows.addView(help,new LayoutParams(-1,-2));
                row("Developer options","Needed once before Wireless debugging can be opened.","Needed",false,"Open",()->actions.aboutDevice());
            }
            boolean canPair=devOptions&&status!=null&&status.canStartPairing();
            row("Wireless debugging",canPair?"Turn it on, then choose Pair device with pairing code. Keep the dialog open while you enter its code.":devOptions?"Available when you start pairing.":"Available after Developer options are enabled.",canPair?"Ready":devOptions?"Waiting":"Waiting",canPair,null,null);
            TextView portHelp=text(pairingPortHelpExpanded?"If automatic discovery fails, switch the keypad to Port and enter the pairing port shown in Android. The code and port are used only for this attempt.":"Pairing service not found?",12,pairingPortHelpExpanded?MUTED:ACCENT,pairingPortHelpExpanded);
            portHelp.setPadding(dp(4),dp(9),dp(4),dp(8));portHelp.setFocusable(true);portHelp.setClickable(true);statusRows.addView(portHelp,new LayoutParams(-1,-2));
            portHelp.setOnClickListener(v->{pairingPortHelpExpanded=!pairingPortHelpExpanded;render(status,step,"",busy);});
            boolean fallbackReady=status!=null&&status.canUsePairingNotification();
            boolean notificationPermission=status!=null&&status.notificationsPermissionGranted;
            row("Pairing fallback","For the pairing fallback.",fallbackReady?"Available":"Needed",fallbackReady,
                fallbackReady?null:notificationPermission?"Settings":"Allow",
                fallbackReady?null:()->{if(notificationPermission)actions.notificationSettings();else actions.notificationPermission();});
        }
        if(paired&&!status.liveHelperReady)usbRescueHelp();
        why("Why does Pocket_Tweak need wireless debugging?","Some controls (screen brightness per display, refresh rate, moving apps between screens, per-app volume) are only open to Android's own shell. Wireless debugging lets Pocket_Tweak start a small helper with those shell rights on this device. It pairs only with this device, never with a computer, and the code you enter is used once. Nothing is sent off the device. You can turn wireless debugging off later; Pocket_Tweak reconnects through USB debugging, without a cable.");
        why("Is it safe?","Yes: the helper runs with the same rights as Android's built-in developer shell, which cannot read other apps' private data or change system files. It only answers Pocket_Tweak, with a secret key created on this device. Uninstalling Pocket_Tweak removes it.");
    }

    private void usbRescueHelp(){
        TextView disclosure=text(usbRescueExpanded?"USB rescue with a computer · Hide":"USB rescue with an authorized computer",12,ACCENT,true);
        disclosure.setPadding(dp(4),dp(9),dp(4),dp(8));disclosure.setFocusable(true);disclosure.setClickable(true);statusRows.addView(disclosure,new LayoutParams(-1,dp(40)));
        disclosure.setOnClickListener(v->{usbRescueExpanded=!usbRescueExpanded;render(status,step,"",busy);});
        if(usbRescueExpanded){
            TextView note=text("For a device that already has a saved Pocket_Tweak pairing: connect USB to a computer authorized for USB debugging, then run the rescue script from the project folder. It starts the helper for this session and keeps your saved wireless pairing; it does not make USB a permanent replacement. Return here and tap Reconnect system controls.",12,MUTED,false);
            note.setLineSpacing(dp(2),1f);note.setPadding(dp(4),0,dp(4),dp(6));statusRows.addView(note,new LayoutParams(-1,-2));
            TextView command=text("python3 scripts/usb-rescue.py --device SERIAL",12,TEXT,true);command.setTextIsSelectable(true);command.setPadding(dp(8),dp(8),dp(8),dp(8));command.setBackground(round(ELEVATED,8));statusRows.addView(command,new LayoutParams(-1,-2));
            Button copy=button("Copy command",false);LayoutParams lp=new LayoutParams(-1,dp(44));lp.topMargin=dp(6);statusRows.addView(copy,lp);
            copy.setOnClickListener(v->{ClipboardManager manager=(ClipboardManager)getContext().getSystemService(Context.CLIPBOARD_SERVICE);if(manager!=null){manager.setPrimaryClip(ClipData.newPlainText("Pocket_Tweak USB rescue", "python3 scripts/usb-rescue.py --device SERIAL"));Toast.makeText(getContext(),"Command copied. Replace SERIAL with the connected device serial.",Toast.LENGTH_LONG).show();}});
        }
    }

    /** Optional: PocketJDSP, the system-wide equalizer that comes with PocketTweak. */
    private void renderEqualizer(){
        title.setText("Equalizer (optional)");
        description.setText("PocketJDSP is Pocket_Tweak's system-wide equalizer, with the Pocket Tweak Profile tuned for the Retroid Pocket 5's speakers. It comes with Pocket_Tweak, so installing takes a moment and no download. You can also install it later from Settings → Pocket_EQ.");
        String installed=JamesDspInstaller.installed(getContext());
        // Arriving here, Skip stays grey for 3 s so it isn't skipped by accident before reading.
        if(installed==null&&eqSkipLockUntil==0){eqSkipLockUntil=android.os.SystemClock.uptimeMillis()+3000;postDelayed(()->{if(step==EQUALIZER)render(status,step,"",busy);},3050);}
        if(installed!=null){
            row("PocketJDSP","Installed. Open it, choose your device's speaker profile (Pocket Tweak Profile on the Retroid Pocket 5), then press Back to return here.","Ready",true,"Open",()->{eqOpened=true;actions.openJamesDsp();});
            if(!eqOpened){
                // Just installed: Continue waits 3 s and Open blinks twice, so the profile gets picked.
                if(eqLockUntil==0){eqLockUntil=android.os.SystemClock.uptimeMillis()+3000;postDelayed(()->render(status,step,"",busy),3050);}
                View added=statusRows.getChildAt(statusRows.getChildCount()-1);
                View open=findButton(added);
                if(open!=null&&!eqBlinked){eqBlinked=true;flashWhite(open);}
            }
        }
        else{
            row("PocketJDSP","Android asks you to confirm the install.","Optional",true,null,null);
            smallAction(JamesDspInstaller.busy()?"Installing…":"Install PocketJDSP",actions::installJamesDsp);
        }
        why("What does PocketJDSP do?","It runs JamesDSP's audio engine on everything the device plays: a speaker-correcting EQ, a limiter, stereo widening and crossfeed. Pocket_Tweak switches it on and off from Settings → Pocket_EQ.");
    }

    // ---- Look: theme, transparency, sliders -----------------------------------------------------

    private String lookTheme;private boolean lookTransparent,lookHorizontal=true,lookInitialized;
    private void renderLook(){
        if(!lookInitialized){lookInitialized=true;lookTheme=ThemeStore.active(getContext()).id;ThemePalette now=ThemeStore.active(getContext());/* Glass is always see-through; the next theme picked shouldn't inherit that. */lookTransparent=!ThemePalette.glassFamily(now.style)&&ThemeStore.transparent(getContext(),now);lookHorizontal=actions.horizontalSliders();}
        title.setText("Choose your look");
        description.setText("Pick a theme, then whether the dashboard is see-through over your game and how its sliders run. The preview updates as you choose; everything can be changed later in Settings → Appearance.");
        DashboardPreview preview=new DashboardPreview(getContext(),previewScale());preview.setHorizontal(lookHorizontal);preview.refresh();
        pinPreview(preview);
        android.widget.GridLayout grid=new android.widget.GridLayout(getContext());grid.setColumnCount(3);
        List<ThemePalette> themes=ThemeStore.all(getContext());
        ThemePalette lookChosenTheme=ThemeStore.find(getContext(),lookTheme);
        for(ThemePalette theme:themes){
            if(theme.variantOf!=null&&!theme.variantOf.equals(theme.id))continue;
            boolean picked=theme.id.equals(lookTheme)||lookChosenTheme!=null&&theme.id.equals(lookChosenTheme.variantOf);
            TextView cell=themeCell(picked&&lookChosenTheme!=null?lookChosenTheme:theme,picked);
            cell.setOnClickListener(v->{lookTheme=theme.id;actions.lookChosen(lookTheme,lookTransparent,lookHorizontal);});
            android.widget.GridLayout.LayoutParams params=new android.widget.GridLayout.LayoutParams(android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED),android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED,1f));
            params.width=0;params.height=dp(40);params.setMargins(dp(3),dp(3),dp(3),dp(3));grid.addView(cell,params);
        }
        statusRows.addView(grid,new LayoutParams(-1,-2));
        if(AlbumTheme.ID.equals(lookTheme)){
            TextView adaptive=SettingsKit.label(getContext(),"Adaptive takes its colours from the album cover of whatever is playing, and changes with every song.",12,ControlStyle.MUTED);
            adaptive.setPadding(dp(4),dp(6),dp(4),dp(4));statusRows.addView(adaptive,new LayoutParams(-1,-2));
        }
        ThemePalette chosenTheme=ThemeStore.find(getContext(),lookTheme);
        if(chosenTheme!=null&&chosenTheme.variantOf!=null){
            // Super: US (purple) or EU (coloured buttons).
            List<ThemePalette> variants=new java.util.ArrayList<>();for(ThemePalette option:themes)if(chosenTheme.variantOf.equals(option.variantOf))variants.add(option);
            String[] labels=new String[variants.size()];int selectedVariant=0;
            for(int i=0;i<variants.size();i++){labels[i]=variants.get(i).variantLabel;if(variants.get(i).id.equals(lookTheme))selectedVariant=i;}
            choiceRow(ThemePalette.DEFAULT_ID.equals(chosenTheme.variantOf)?"Mode":chosenTheme.name+" colours",labels,selectedVariant,true,index->{lookTheme=variants.get(index).id;actions.lookChosen(lookTheme,lookTransparent,lookHorizontal);});
        }
        boolean glass=chosenTheme!=null&&ThemePalette.glassFamily(chosenTheme.style);
        choiceRow("Transparent",new String[]{"Solid","See-through"},glass||lookTransparent?1:0,!glass,index->{lookTransparent=index==1;actions.lookChosen(lookTheme,lookTransparent,lookHorizontal);});
        choiceRow("Sliders",new String[]{"Horizontal","Vertical"},lookHorizontal?0:1,true,index->{lookHorizontal=index==0;actions.lookChosen(lookTheme,lookTransparent,lookHorizontal);});
    }

    /** Wide screens pin the preview beside the choices; narrow ones show it above them. */
    private boolean pinned(){return getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density>=600;}
    private float previewScale(){
        float available=getResources().getDisplayMetrics().widthPixels-dp(48);
        float pane=pinned()?(available-dp(16))*PREVIEW_WEIGHT:available;
        return Math.min(pinned()?.62f:.5f,pane/dp(DashboardPreview.WIDTH_DP));
    }

    private void pinPreview(View preview){
        if(!pinned()){
            LayoutParams inline=new LayoutParams(-2,-2);inline.gravity=Gravity.CENTER_HORIZONTAL;inline.bottomMargin=dp(10);
            statusRows.addView(preview,0,inline);
            return;
        }
        android.widget.FrameLayout.LayoutParams params=new android.widget.FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        params.topMargin=dp(6);previewPane.addView(preview,params);
        TextView caption=text(step==LOOK?"Live preview":"Starting dashboard",11,MUTED,true);caption.setAllCaps(true);caption.setLetterSpacing(.08f);
        android.widget.FrameLayout.LayoutParams captionParams=new android.widget.FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        captionParams.topMargin=dp(14)+Math.round(dp(DashboardPreview.HEIGHT_DP)*previewScale());previewPane.addView(caption,captionParams);
    }

    private TextView themeCell(ThemePalette theme,boolean selected){
        TextView cell=text(theme.name,11.5f,theme.text|0xff000000,true);cell.setSingleLine(true);cell.setEllipsize(android.text.TextUtils.TruncateAt.END);cell.setPadding(dp(6),0,dp(6),0);cell.setGravity(Gravity.CENTER);cell.setFocusable(true);cell.setClickable(true);
        GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{theme.background|0xff000000,theme.surface|0xff000000});
        shape.setCornerRadius(dp(14));shape.setStroke(dp(selected?3:1),selected?(theme.accent|0xff000000):ControlStyle.OUTLINE);cell.setBackground(shape);
        return cell;
    }

    private void choiceRow(String label,String[] options,int selected,boolean enabled,java.util.function.IntConsumer chosen){
        LinearLayout row=new LinearLayout(getContext());row.setGravity(Gravity.CENTER_VERTICAL);LayoutParams rowParams=new LayoutParams(-1,dp(52));rowParams.topMargin=dp(8);statusRows.addView(row,rowParams);
        TextView name=text(label,13,TEXT,true);row.addView(name,new LayoutParams(dp(92),-2));
        for(int i=0;i<options.length;i++){
            final int index=i;Button option=button(options[i],i==selected);option.setEnabled(enabled);option.setAlpha(enabled?1f:.5f);
            LayoutParams params=new LayoutParams(0,dp(44),1);if(i>0)params.leftMargin=dp(6);row.addView(option,params);
            option.setOnClickListener(v->chosen.accept(index));
        }
    }

    // ---- Starting dashboard ------------------------------------------------------------------------

    private String preset;
    private void renderProfile(){
        if(preset==null)preset=DashboardPresets.chosen(getContext());
        title.setText("Pick your dashboard");
        description.setText("Choose what the dashboard shows out of the box. You can add, remove, move and resize everything later in Settings → Pocket_Dash.");
        DashboardPreview preview=new DashboardPreview(getContext(),previewScale());preview.setLayout(DashboardPresets.layout(preset));preview.setHorizontal(actions.horizontalSliders());preview.refresh();
        pinPreview(preview);
        for(int i=0;i<DashboardPresets.IDS.length;i++){
            String id=DashboardPresets.IDS[i];boolean selected=id.equals(preset);
            LinearLayout card=new LinearLayout(getContext());card.setOrientation(VERTICAL);card.setPadding(dp(16),dp(12),dp(16),dp(12));card.setFocusable(true);card.setClickable(true);
            GradientDrawable shape=round(selected?ACCENT:SURFACE,18);card.setBackground(shape);
            TextView name=text(DashboardPresets.NAMES[i],15,selected?BG:TEXT,true);card.addView(name,new LayoutParams(-1,-2));
            TextView about=text(DashboardPresets.DESCRIPTIONS[i],12.5f,selected?BG:MUTED,false);about.setPadding(0,dp(4),0,0);about.setLineSpacing(dp(1),1f);card.addView(about,new LayoutParams(-1,-2));
            LayoutParams params=new LayoutParams(-1,-2);params.topMargin=dp(8);statusRows.addView(card,params);
            card.setOnClickListener(v->{preset=id;actions.presetChosen(id);render(status,step,"",busy);});
        }
    }

    private void renderShortcut(){
        title.setText("Set a button shortcut");
        description.setText("Choose a controller button or a combination of up to three. Release the buttons, then save. Continue when the live checks are ready.");
        String saved=ShortcutMatcher.normalize(actions.savedShortcuts());
        boolean configured=status!=null&&status.shortcutConfigured&&!saved.isEmpty();
        if(configured){
            String first=saved.split(";")[0];
            row("Dashboard shortcut",ShortcutLabels.label(first),"Ready",true,null,null);
            if(saved.split(";").length>1){TextView extra=text("+"+(saved.split(";").length-1)+" more saved",12,MUTED,false);extra.setPadding(dp(12),dp(4),0,0);statusRows.addView(extra,new LayoutParams(-1,-2));}
        }else{
            row("Dashboard shortcut","One valid button or combination is required before setup can finish.","Needed",false,null,null);
            smallAction("Use THUMBR (recommended)",()->actions.saveShortcut(Integer.toString(KeyEvent.KEYCODE_BUTTON_THUMBR)));
        }
        TextView recommended=text("THUMBR (pressing the right stick) is recommended: games and emulator hotkeys rarely use it, so opening the dashboard never clashes with play.",12.5f,MUTED,false);
        recommended.setLineSpacing(dp(2),1f);recommended.setPadding(dp(4),dp(8),dp(4),dp(4));statusRows.addView(recommended,new LayoutParams(-1,-2));

        if(recordingShortcut){
            TextView capture=text(captureMessage.isEmpty()?"Press one button or hold up to three together.":captureMessage,13,MUTED,false);
            capture.setLineSpacing(dp(2),1f);capture.setPadding(dp(4),dp(8),dp(4),dp(4));statusRows.addView(capture,new LayoutParams(-1,-2));
            boolean candidateReady=heldShortcutKeys.isEmpty()&&!candidateShortcutKeys.isEmpty()&&candidateShortcutKeys.size()<=3;
            boolean hasCandidate=!candidateShortcutKeys.isEmpty();
            String label=hasCandidate?ShortcutLabels.label(joinKeys(candidateShortcutKeys)):"";
            String candidateText=!hasCandidate?"Press a button":candidateShortcutKeys.size()>3?"Use no more than three buttons":!heldShortcutKeys.isEmpty()?"Holding: "+label:"Captured: "+label;
            TextView candidate=text(candidateText,14,TEXT,true);candidate.setPadding(dp(4),dp(2),0,dp(4));statusRows.addView(candidate,new LayoutParams(-1,-2));
            Button recordOrSave=button(hasCandidate&&candidateShortcutKeys.size()<=3?"Save shortcut":"Cancel recording",hasCandidate&&candidateShortcutKeys.size()<=3);
            boolean canAct=candidateReady||!hasCandidate||candidateShortcutKeys.size()>3;
            recordOrSave.setEnabled(canAct);recordOrSave.setAlpha(canAct?1f:.5f);LayoutParams actionParams=new LayoutParams(-1,dp(44));actionParams.topMargin=dp(2);statusRows.addView(recordOrSave,actionParams);
            recordOrSave.setOnClickListener(v->{
                if(!candidateReady){stopShortcutCapture();return;}
                int[] keys=candidateShortcutKeys.stream().mapToInt(Integer::intValue).toArray();
                if(!ShortcutMatcher.canAdd(actions.savedShortcuts(),keys)){captureMessage="This overlaps a saved shortcut. Record a different button or combination.";render(status,step,"",busy);return;}
                actions.saveShortcut(joinKeys(candidateShortcutKeys));stopShortcutCapture();captureMessage="Shortcut saved.";render(status,step,"",busy);
            });
        }else{
            Button record=button(configured?"Add another shortcut":"Record a button shortcut",false);
            LayoutParams recordParams=new LayoutParams(-1,dp(48));recordParams.topMargin=dp(8);statusRows.addView(record,recordParams);
            record.setOnClickListener(v->startShortcutCapture());
        }
    }

    private void startShortcutCapture(){
        heldShortcutKeys.clear();candidateShortcutKeys.clear();captureMessage="Waiting for the controller…";recordingShortcut=true;render(status,step,"",busy);
        actions.beginShortcutCapture(new SetupShortcutCapture.Listener(){
            @Override public void onReady(){if(recordingShortcut){captureMessage="Press one button or hold up to three together.";render(status,step,"",busy);}}
            @Override public void onKey(int keyCode,boolean down){
                if(!recordingShortcut)return;
                if(keyCode<=0||keyCode==KeyEvent.KEYCODE_HOME||keyCode==KeyEvent.KEYCODE_POWER||keyCode==KeyEvent.KEYCODE_UNKNOWN)return;
                if(down){if(heldShortcutKeys.isEmpty())candidateShortcutKeys.clear();heldShortcutKeys.add(keyCode);candidateShortcutKeys.add(keyCode);}
                else heldShortcutKeys.remove(keyCode);
                if(candidateShortcutKeys.size()>3)captureMessage="Use no more than three buttons.";
                render(status,step,"",busy);
            }
            @Override public void onError(String message){recordingShortcut=false;heldShortcutKeys.clear();candidateShortcutKeys.clear();actions.endShortcutCapture();captureMessage=message==null?"Controller recording is unavailable. Reconnect system controls and try again.":message;render(status,step,"",busy);}
        });
    }

    private void stopShortcutCapture(){if(recordingShortcut){recordingShortcut=false;actions.endShortcutCapture();}heldShortcutKeys.clear();candidateShortcutKeys.clear();render(status,step,"",busy);}
    private static String joinKeys(TreeSet<Integer> keys){List<String> values=new ArrayList<>();for(int key:keys)values.add(Integer.toString(key));return String.join(",",values);}

    private void pairAgainHelp(SetupReadiness.Status current){
        TextView disclosure=text(pairAgainHelpExpanded?"Trouble reconnecting? Hide details":"Trouble reconnecting?",12,ACCENT,true);disclosure.setPadding(dp(4),dp(8),dp(4),dp(6));disclosure.setFocusable(true);disclosure.setClickable(true);statusRows.addView(disclosure,new LayoutParams(-1,dp(38)));
        disclosure.setOnClickListener(v->{pairAgainHelpExpanded=!pairAgainHelpExpanded;render(status,step,"",busy);});
        if(pairAgainHelpExpanded){String setupLog=OnDeviceBridge.setupLog(getContext());
            if(setupLog!=null){TextView logNote=text("Still stuck? Copy the setup log and send it to the developer (GitHub issue or Reddit). It says why the control service didn't start, and holds no personal data.",12,MUTED,false);logNote.setLineSpacing(dp(2),1f);logNote.setPadding(dp(4),0,dp(4),dp(6));statusRows.addView(logNote,new LayoutParams(-1,-2));
                Button copyLog=button("Copy setup log",false);statusRows.addView(copyLog,new LayoutParams(-1,dp(44)));
                copyLog.setOnClickListener(v->{ClipboardManager manager=(ClipboardManager)getContext().getSystemService(Context.CLIPBOARD_SERVICE);if(manager!=null){manager.setPrimaryClip(android.content.ClipData.newPlainText("Pocket_Tweak setup log",setupLog));android.widget.Toast.makeText(getContext(),"Setup log copied",android.widget.Toast.LENGTH_SHORT).show();}});}
            TextView note=text("If you removed Pocket_Tweak from Android’s paired devices, pair it again with a new code.",12,MUTED,false);note.setLineSpacing(dp(2),1f);note.setPadding(dp(4),0,dp(4),dp(6));statusRows.addView(note,new LayoutParams(-1,-2));Button pairAgain=button("Use a new pairing code",false);statusRows.addView(pairAgain,new LayoutParams(-1,dp(44)));pairAgain.setOnClickListener(v->actions.pairAgain());}
    }

    private void row(String heading,String detail,String stateText,boolean complete,String buttonText,Runnable action){
        LinearLayout row=new LinearLayout(getContext());row.setOrientation(HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);boolean tight=step==WELCOME&&low();row.setPadding(dp(12),dp(tight?6:8),dp(8),dp(tight?6:8));row.setBackground(round(SURFACE,16));
        LayoutParams params=new LayoutParams(-1,-2);params.topMargin=dp(tight?5:6);statusRows.addView(row,params);
        LinearLayout copy=new LinearLayout(getContext());copy.setOrientation(VERTICAL);copy.setGravity(Gravity.CENTER_VERTICAL);LayoutParams copyParams=new LayoutParams(0,-2,1);copyParams.rightMargin=dp(8);row.addView(copy,copyParams);
        TextView title=text(heading,14,TEXT,true);copy.addView(title,new LayoutParams(-1,-2));TextView subtitle=text(detail,12,MUTED,false);subtitle.setLineSpacing(dp(1),1f);copy.addView(subtitle,new LayoutParams(-1,-2));
        if(action!=null){Button button=button(buttonText==null?stateText:buttonText,false);row.addView(button,new LayoutParams(dp(88),dp(44)));button.setOnClickListener(v->action.run());}
        else if(!stateText.isEmpty()){TextView stateTextView=text(stateText,11,complete?ACCENT:WARNING,true);stateTextView.setGravity(Gravity.CENTER);stateTextView.setPadding(dp(8),0,dp(4),0);row.addView(stateTextView,new LayoutParams(-2,dp(40)));}
    }

    private void primaryAction(){
        if(busy)return;
        if(step==WELCOME){actions.next();return;}
        if(step==FEATURES){if(lastStep())actions.finish();else actions.next();return;}
        if(step==RESTRICTED){if(status==null){actions.refresh();return;}if(!status.accessibilityEnabled&&!status.accessibilityBound&&status.liveHelperReady){actions.grantAccess();return;}actions.next();return;}
        if(step==LOOK||step==EQUALIZER&&JamesDspInstaller.installed(getContext())!=null){actions.next();return;}
        if(step==EQUALIZER){actions.skipJamesDsp();return;}
        if(step==PROFILE){if(status==null){actions.refresh();return;}actions.finish();return;}
        if(step==PERMISSIONS){if(status==null){actions.refresh();return;}if(!status.overlayAllowed){actions.overlayPermission();return;}if(!status.notificationsPermissionGranted){actions.notificationPermission();return;}actions.next();}
        else if(step==PAIRING){if(status!=null&&status.paired&&status.liveHelperReady&&status.usbDebuggingEnabled)actions.next();else if(status!=null&&status.paired)actions.reconnect();else if(status==null){actions.refresh();}else if(!status.notificationsPermissionGranted){actions.notificationPermission();}else if(!developerOptionsEnabled())actions.aboutDevice();else actions.pairThisDevice();}
        else if(status==null)actions.refresh();
        else if(!status.shortcutConfigured&&status.paired&&!status.liveHelperReady)actions.reconnect();
        else if(status.canFinish())actions.next();
        else if(status.paired)actions.reconnect();
        else actions.pairThisDevice();
    }
    private boolean eqOpened,eqBlinked;private long eqLockUntil,eqSkipLockUntil;
    /** Flashes a button white twice (a white layer over it fades in and out). */
    private void flashWhite(View button){
        android.graphics.drawable.GradientDrawable white=new android.graphics.drawable.GradientDrawable();
        white.setColor(0xffffffff);white.setCornerRadius(dp(24));white.setAlpha(0);
        button.setForeground(white);
        android.animation.ValueAnimator flash=android.animation.ValueAnimator.ofInt(0,235,0,235,0);
        flash.setDuration(1100);flash.setStartDelay(250);
        flash.addUpdateListener(a->{white.setAlpha((Integer)a.getAnimatedValue());button.invalidate();});
        flash.addListener(new android.animation.AnimatorListenerAdapter(){@Override public void onAnimationEnd(android.animation.Animator animation){button.setForeground(null);}});
        flash.start();
    }
    private static View findButton(View view){
        if(view instanceof android.widget.Button)return view;
        if(view instanceof android.view.ViewGroup)for(int i=0;i<((android.view.ViewGroup)view).getChildCount();i++){View found=findButton(((android.view.ViewGroup)view).getChildAt(i));if(found!=null)return found;}
        return null;
    }
    private boolean primaryEnabled(){if(step==FEATURES)return !actions.features().isEmpty();if(step==EQUALIZER&&android.os.SystemClock.uptimeMillis()<Math.max(eqLockUntil,eqSkipLockUntil))return false;if(step==WELCOME)return true;if(step==RESTRICTED||step==PERMISSIONS||step==PAIRING)return status!=null;if(step==EQUALIZER||step==LOOK)return true;if(status==null)return false;if(step==PROFILE)return status.canFinish();if(!status.shortcutConfigured)return status.paired&&!status.liveHelperReady;return status.canFinish()||status.paired||status.needsPairing();}
    private String primaryTitle(){
        if(waiting&&step==RESTRICTED)return "Please wait…";
        if(busy)return "Checking…";
        if(step==WELCOME)return "Get started";
        if(step==FEATURES)return actions.features().isEmpty()?"Pick at least one":lastStep()?"Finish setup":"Continue";
        if(lastStep()&&"Continue".equals(continueTitle()))return "Finish setup";
        return continueTitle();
    }
    private String continueTitle(){
        if(step==RESTRICTED){if(status==null)return "Checking…";if(!status.accessibilityEnabled&&!status.accessibilityBound&&status.liveHelperReady)return "Turn on accessibility";return status.accessibilityBound?"Continue":"Skip for now";}
        if(step==EQUALIZER)return JamesDspInstaller.installed(getContext())==null?"Skip":"Continue";
        if(step==LOOK)return "Continue";
        if(step==PROFILE)return status!=null&&status.canFinish()?"Finish setup":"Waiting for system checks";
        if(step==PERMISSIONS){if(status==null)return "Checking permissions…";if(!status.overlayAllowed)return "Allow display over apps";if(!status.notificationsPermissionGranted)return "Allow notifications";return "Continue";}
        if(step==PAIRING){if(status==null)return "Check pairing";if(status.paired&&status.liveHelperReady&&status.usbDebuggingEnabled)return "Continue";if(status.paired)return status.usbDebuggingEnabled?"Reconnect system controls":"Enable USB debugging";if(!status.notificationsPermissionGranted)return "Allow notifications";if(!developerOptionsEnabled())return "Open About device";return status.canStartPairing()?"Start pairing":"Pair this device";}
        if(status!=null&&status.canFinish())return "Continue";
        if(status!=null&&!status.shortcutConfigured&&status.paired&&!status.liveHelperReady)return "Reconnect system controls";
        if(status!=null&&!status.shortcutConfigured)return "Record a button shortcut first";
        if(status!=null&&status.paired)return "Reconnect system controls";
        return status!=null&&status.needsPairing()?"Pair this device":"Finish setup";
    }

    private boolean developerOptionsEnabled(){
        try{return android.provider.Settings.Global.getInt(getContext().getContentResolver(),android.provider.Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,0)==1;}
        catch(Exception ignored){return false;}
    }

    private void smallAction(String label,Runnable action){
        Button button=button(label,false);LayoutParams params=new LayoutParams(-1,dp(44));params.topMargin=dp(8);statusRows.addView(button,params);button.setOnClickListener(v->action.run());
    }

    private Button button(String label,boolean filled){Button button=new Button(getContext());button.setText(label);button.setTextSize(13);button.setAllCaps(false);button.setMinWidth(0);button.setMinimumWidth(0);button.setPadding(dp(8),0,dp(8),0);GradientDrawable bg=round(filled?ACCENT:ELEVATED,22);button.setBackground(bg);button.setTextColor(filled?BG:TEXT);return button;}
    private TextView text(String value,float size,int color,boolean medium){TextView text=new TextView(getContext());text.setText(value);text.setTextSize(size);text.setTextColor(color);text.setTypeface(Typeface.create(medium?"sans-serif-medium":"sans-serif",Typeface.NORMAL));text.setIncludeFontPadding(false);return text;}
    private GradientDrawable round(int color,int radius){GradientDrawable shape=new GradientDrawable();shape.setColor(color);shape.setCornerRadius(dp(radius));return shape;}
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
