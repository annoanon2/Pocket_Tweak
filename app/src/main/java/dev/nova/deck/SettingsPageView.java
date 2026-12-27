package dev.nova.deck;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Full-display PocketTweak settings surface hosted above, and alongside, the dashboard window. */
final class SettingsPageView extends FrameLayout {
    private final int BASE=ControlStyle.BACKGROUND, RAIL=ControlStyle.BACKGROUND, SELECTED=ControlStyle.ELEVATED;
    private final int TEXT=ControlStyle.TEXT, MUTED=ControlStyle.MUTED, ACCENT=ControlStyle.TEXT, FOCUS=ControlStyle.RED;
    private final java.util.List<SettingsCatalog.Page> pages;
    /** The tab each page was on last, so coming back to a page returns to it. */
    private static final Map<String,String> lastTabs=new java.util.HashMap<>();

    private final OverlayService host;
    private final LinearLayout rail,content;
    private final ScrollView scroll,railScroll;
    private final LinearLayout pageHeading;
    private final Map<String,LinearLayout> categoryViews=new LinkedHashMap<>();
    private final Set<Integer> activationKeys=new HashSet<>(),backKeys=new HashSet<>();
    private String category,shownInRail;
    private final android.widget.EditText search;
    /** Matches of the search, in place of the topics. */
    private final LinearLayout results;

    SettingsPageView(Context context,OverlayService host,String initialCategory){
        super(context);this.host=host;pages=SettingsCatalog.pages(host.homeMode(),DevTools.ENABLED);category=SettingsCatalog.resolve(pages,initialCategory);
        setBackgroundColor(BASE);setClickable(true);setFocusable(true);setFocusableInTouchMode(true);setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);

        LinearLayout page=new LinearLayout(context);page.setOrientation(LinearLayout.VERTICAL);addView(page,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout header=new LinearLayout(context);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(host.dp(8),0,host.dp(20),0);header.setBackgroundColor(RAIL);page.addView(header,new LinearLayout.LayoutParams(-1,host.dp(56)));
        BackButton back=new BackButton(context);back.setContentDescription(host.homeMode()?"Close Pocket_Tweak":"Back to dashboard");back.setFocusable(true);back.setFocusableInTouchMode(false);back.setClickable(true);back.setOnClickListener(v->host.exitSettingsPage());header.addView(back,new LinearLayout.LayoutParams(host.dp(48),host.dp(48)));
        TextView title=new TextView(context);title.setText(host.homeMode()?"Pocket_Tweak":"Settings");title.setTextSize(20);title.setTextColor(TEXT);title.setTypeface(ControlStyle.dot(context));title.setAllCaps(true);title.setLetterSpacing(.04f);title.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams titleParams=new LinearLayout.LayoutParams(0,-1,1);titleParams.leftMargin=host.dp(8);header.addView(title,titleParams);

        LinearLayout body=new LinearLayout(context);body.setOrientation(LinearLayout.HORIZONTAL);page.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        rail=new LinearLayout(context);rail.setOrientation(LinearLayout.VERTICAL);rail.setBackgroundColor(RAIL);rail.setPadding(host.dp(8),host.dp(10),host.dp(8),host.dp(10));railScroll=new ScrollView(context);railScroll.setVerticalScrollBarEnabled(false);railScroll.setFillViewport(true);railScroll.setBackgroundColor(RAIL);railScroll.addView(rail,new ScrollView.LayoutParams(-1,-2));body.addView(railScroll,new LinearLayout.LayoutParams(host.dp(getResources().getConfiguration().screenWidthDp>=700?236:184),-1));
        View separator=new View(context);separator.setBackgroundColor(ControlStyle.DIVIDER);body.addView(separator,new LinearLayout.LayoutParams(host.dp(1),-1));
        scroll=new ScrollView(context);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(true);scroll.setScrollbarFadingEnabled(false);scroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        GradientDrawable scrollbarTrack=new GradientDrawable();scrollbarTrack.setColor(ControlStyle.DIVIDER);scrollbarTrack.setSize(host.dp(3),host.dp(1));scroll.setVerticalScrollbarTrackDrawable(scrollbarTrack);
        GradientDrawable scrollbarThumb=new GradientDrawable();scrollbarThumb.setColor(MUTED);scrollbarThumb.setCornerRadius(host.dp(2));scrollbarThumb.setSize(host.dp(3),host.dp(28));scroll.setVerticalScrollbarThumbDrawable(scrollbarThumb);
        body.addView(scroll,new LinearLayout.LayoutParams(0,-1,1));
        content=new LinearLayout(context);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(host.dp(24),host.dp(18),host.dp(24),host.dp(24));scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        pageHeading=new LinearLayout(context);pageHeading.setGravity(Gravity.CENTER_VERTICAL);pageHeading.setPadding(0,0,0,host.dp(12));SettingsCards.letGlowOut(pageHeading);content.addView(pageHeading,new LinearLayout.LayoutParams(-1,-2));

        search=new android.widget.EditText(context);search.setSingleLine(true);search.setHint("Search settings");search.setTextSize(14);host.styleSettingsEditText(search);search.setBackgroundTintList(null);search.setBackground(tabBackground());search.setPadding(host.dp(16),0,host.dp(12),0);search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH|android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setContentDescription("Search settings");search.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            @Override public void onTextChanged(CharSequence t,int a,int b,int c){}
            @Override public void afterTextChanged(android.text.Editable t){showResults(t.toString());}
        });
        rail.addView(search,new LinearLayout.LayoutParams(-1,host.dp(46)));results=new LinearLayout(context);results.setOrientation(LinearLayout.VERTICAL);results.setVisibility(GONE);rail.addView(results,new LinearLayout.LayoutParams(-1,-2));
        String group="";
        for(final SettingsCatalog.Page target:pages){
            if(!target.group.equals(group)){group=target.group;rail.addView(railHeading(group),new LinearLayout.LayoutParams(-1,-2));}
            LinearLayout item=new LinearLayout(context);item.setGravity(Gravity.CENTER_VERTICAL);item.setPadding(host.dp(10),host.dp(4),host.dp(8),host.dp(4));item.setFocusable(true);item.setFocusableInTouchMode(false);item.setClickable(true);
            item.addView(picture(target.icon),new LinearLayout.LayoutParams(host.dp(34),host.dp(34)));
            TextView name=SettingsKit.label(context,target.label,14,TEXT);name.setMaxLines(2);LinearLayout.LayoutParams nameParams=new LinearLayout.LayoutParams(0,-2,1);nameParams.leftMargin=host.dp(10);item.addView(name,nameParams);
            item.setOnClickListener(v->{enterOnKey=true;String last=lastTabs.get(target.label);selectCategory(target.has("lights")?LedSettings.tab(getContext()):last!=null&&target.has(last)?last:target.firstTab());});
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,host.dp(46));params.topMargin=host.dp(2);rail.addView(item,params);categoryViews.put(target.label,item);
        }
        renderCategory();
        setAlpha(1f);setTranslationX(0f);
        UiFeedback.installFocusSounds(this);
    }

    @Override public boolean dispatchGenericMotionEvent(android.view.MotionEvent event){
        if(ControllerTestView.motion(event))return true;
        if(event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK)){hatX=event.getAxisValue(android.view.MotionEvent.AXIS_HAT_X);hatY=event.getAxisValue(android.view.MotionEvent.AXIS_HAT_Y);}
        return super.dispatchGenericMotionEvent(event);
    }
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event){
        UiFeedback.touch(this,event);
        return super.dispatchTouchEvent(event);
    }

    private float hatX,hatY;
    /**
     * While the LEDs react to tilting, people tilt the sticks to see it: they must not move through the page
     * then. Android turns a stick into D-pad presses of its own (marked as fallback); the real D-pad stays.
     */
    private boolean stickPress(KeyEvent event){
        int key=event.getKeyCode();boolean across=key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT,along=key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN;
        if(!across&&!along||event.getAction()!=KeyEvent.ACTION_DOWN||(event.getFlags()&KeyEvent.FLAG_FALLBACK)==0||!event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK))return false;
        if((across?hatX:hatY)!=0)return false;
        return ("lights".equals(category)||"ledlab".equals(category))&&StickLights.usesTilt(getContext());
    }
    private android.widget.Button floating;
    private void floatingButton(){
        boolean lab="ledlab".equals(category)&&StickLights.supported(getContext());
        if(!lab){if(floating!=null){removeView(floating);floating=null;}return;}
        if(floating!=null)return;
        floating=LedLabPage.saveButton(host,getContext());
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(host.dp(132),host.dp(52),Gravity.BOTTOM|Gravity.RIGHT);params.rightMargin=host.dp(24);params.bottomMargin=host.dp(18);addView(floating,params);
    }

    String category(){return category;}

    void animateIn(){post(()->{setTranslationX(getWidth());animate().translationX(0).setDuration(200).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();});}
    void animateOut(Runnable finished){animate().translationX(getWidth()).setDuration(190).setInterpolator(new android.view.animation.AccelerateInterpolator()).withEndAction(finished).start();}

    /** Rebuilds the page in place: same scroll position and the same control keeps focus. */
    void refreshCurrent(){
        int y=scroll.getScrollY();
        View focused=content.findFocus();
        int focusIndex=focused==null?-1:content.getFocusables(View.FOCUS_DOWN).indexOf(focused);
        renderCategory();
        scroll.scrollTo(0,y);
        scroll.post(()->{
            scroll.scrollTo(0,y);
            if(focusIndex>=0){java.util.ArrayList<View> now=content.getFocusables(View.FOCUS_DOWN);if(focusIndex<now.size())now.get(focusIndex).requestFocus();}
        });
    }
    int scrollPosition(){return scroll.getScrollY();}
    /** Restores the scroll offset after the page is rebuilt, for example for a theme change. */
    void restoreScroll(int y){if(y<=0)return;scroll.post(()->scroll.scrollTo(0,y));}

    void selectCategory(String next){if(!validCategory(next)||category.equals(next))return;String previous=category;category=next;host.settingsCategoryChanged(previous,next);renderCategory();}

    private boolean validCategory(String value){return SettingsCatalog.find(pages,value)!=null;}

    private void renderCategory(){
        boolean tabFocused=tabRow!=null&&tabRow.findFocus()!=null;
        SettingsCatalog.Page page=SettingsCatalog.pageOf(pages,category);SettingsCatalog.Tab tab=SettingsCatalog.find(pages,category);
        lastTabs.put(page.label,category);
        for(Map.Entry<String,LinearLayout> entry:categoryViews.entrySet()){
            LinearLayout item=entry.getValue();boolean selected=entry.getKey().equals(page.label);item.setSelected(selected);item.setBackground(categoryBackground());item.setContentDescription((selected?"Selected, ":"")+entry.getKey());
            if(selected&&!page.label.equals(shownInRail)){shownInRail=page.label;railScroll.post(()->showInRail(item));}
        }
        renderHeading(page);
        content.removeViews(1,Math.max(0,content.getChildCount()-1));tabRow=null;
        TextView selectedTab=page.tabs.size()>1?addTabs(page):null;
        host.populateSettingsCategory(tab,content,page.feature!=null);
        floatingButton();
        Fonts.apply(this);
        powerSliders(page);
        scroll.scrollTo(0,0);
        if(tabFocused&&selectedTab!=null){selectedTab.requestFocus();return;}
        View selected=categoryViews.get(page.label);if(selected!=null&&findFocus()==null)selected.requestFocus();
    }

    private LinearLayout tabRow;
    /** A page's tabs: a row of pills under its heading. Returns the selected one. */
    private TextView addTabs(SettingsCatalog.Page page){
        // Large pills, at most three beside each other, so none of them is easy to miss.
        int count=page.tabs.size(),across=count<=3?count:count==4?2:3;tabRow=new LinearLayout(getContext());tabRow.setOrientation(LinearLayout.VERTICAL);TextView chosen=null;LinearLayout line=null;
        for(int i=0;i<count;i++){
            if(i%across==0){line=new LinearLayout(getContext());LinearLayout.LayoutParams lineParams=new LinearLayout.LayoutParams(-1,host.dp(50));if(i>0)lineParams.topMargin=host.dp(6);tabRow.addView(line,lineParams);}
            SettingsCatalog.Tab tab=page.tabs.get(i);boolean selected=tab.id.equals(category);
            TextView pill=new TextView(getContext());pill.setText(tab.label);pill.setTextSize(15);pill.setTypeface(ControlStyle.MEDIUM);pill.setGravity(Gravity.CENTER);pill.setSingleLine(true);pill.setEllipsize(android.text.TextUtils.TruncateAt.END);pill.setPadding(host.dp(8),0,host.dp(8),0);
            pill.setFocusable(true);pill.setClickable(true);pill.setSelected(selected);pill.setBackground(tabBackground());pill.setTextColor(selected?ControlStyle.ON_INVERSE:TEXT);pill.setContentDescription((selected?"Selected, ":"")+tab.label);
            pill.setOnClickListener(v->selectCategory(tab.id));
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-1,1);if(i%across>0)params.leftMargin=host.dp(6);line.addView(pill,params);
            if(selected)chosen=pill;
        }
        LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,-2);rowParams.bottomMargin=host.dp(8);content.addView(tabRow,rowParams);
        return chosen;
    }
    private Drawable tabBackground(){
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused,android.R.attr.state_selected},pill(ControlStyle.INVERSE,FOCUS));
        states.addState(new int[]{android.R.attr.state_focused},pill(SELECTED,FOCUS));
        states.addState(new int[]{android.R.attr.state_selected},pill(ControlStyle.INVERSE,0));
        states.addState(new int[]{},pill(SELECTED,ControlStyle.OUTLINE));return states;
    }

    private Drawable ripple(Drawable base){return new RippleDrawable(ColorStateList.valueOf(ControlStyle.rippleTint()),base,null);}
    /** The open page has an outlined card, like a picked row in setup; controller focus makes the outline red. */
    private Drawable categoryBackground(){
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused},railCard(SELECTED,FOCUS,2));
        states.addState(new int[]{android.R.attr.state_selected},railCard(SELECTED,ControlStyle.OUTLINE,1));
        states.addState(new int[]{android.R.attr.state_pressed},railCard(SELECTED,0,0));
        states.addState(new int[]{},railCard(0x00000000,0,0));return states;
    }
    private GradientDrawable railCard(int color,int stroke,int width){
        GradientDrawable shape=new GradientDrawable();shape.setColor(color);shape.setCornerRadius(host.dp(16));if(width>0)shape.setStroke(Math.max(1,host.dp(width)),stroke);return shape;
    }
    private View picture(String icon){android.widget.ImageView view=new android.widget.ImageView(getContext());view.setImageDrawable(new FeatureIcon(icon));return view;}
    private TextView railHeading(String group){
        TextView view=SettingsKit.label(getContext(),group,11,MUTED);view.setTypeface(ControlStyle.MEDIUM);view.setAllCaps(true);view.setLetterSpacing(.1f);view.setPadding(host.dp(12),host.dp(rail.getChildCount()==0?4:16),0,host.dp(4));return view;
    }
    private void showResults(String query){
        boolean searching=!query.trim().isEmpty();results.removeAllViews();results.setVisibility(searching?VISIBLE:GONE);
        for(int i=0;i<rail.getChildCount();i++){View child=rail.getChildAt(i);if(child!=search&&child!=results)child.setVisibility(searching?GONE:VISIBLE);}
        if(!searching)return;
        java.util.List<SettingsSearch.Hit> hits=SettingsSearch.find(query,pages);int shown=0;
        for(SettingsSearch.Hit hit:hits){
            if(++shown>12)break;SettingsCatalog.Page page=SettingsCatalog.pageOf(pages,hit.tab);
            LinearLayout item=new LinearLayout(getContext());item.setGravity(Gravity.CENTER_VERTICAL);item.setPadding(host.dp(10),host.dp(4),host.dp(8),host.dp(4));item.setFocusable(true);item.setClickable(true);item.setBackground(categoryBackground());
            item.addView(picture(page.icon),new LinearLayout.LayoutParams(host.dp(30),host.dp(30)));
            LinearLayout words=new LinearLayout(getContext());words.setOrientation(LinearLayout.VERTICAL);LinearLayout.LayoutParams wordParams=new LinearLayout.LayoutParams(0,-2,1);wordParams.leftMargin=host.dp(10);item.addView(words,wordParams);
            TextView name=SettingsKit.label(getContext(),page.label,14,TEXT);name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(name);TextView option=SettingsKit.label(getContext(),hit.title,11.5f,MUTED);option.setMaxLines(2);words.addView(option);item.setContentDescription(hit.title+", "+page.label);
            item.setOnClickListener(v->{((InputMethodManager)getContext().getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(getWindowToken(),0);enterOnKey=true;selectCategory(hit.tab);content.post(()->pointAt(hit.title));});
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.topMargin=host.dp(2);results.addView(item,params);
        }
        if(hits.isEmpty()){TextView none=SettingsKit.label(getContext(),"Nothing found. Try another word.",13,MUTED);none.setPadding(host.dp(10),host.dp(12),host.dp(10),0);results.addView(none);}
        Fonts.apply(results);railScroll.scrollTo(0,0);
    }
    /** Scrolls to the option that was searched for and blinks it. */
    private void pointAt(String title){
        View[] best=new View[1];int[] score={45};bestLine(content,title,best,score);
        if(best[0]==null)return;
        // The whole row, not just its words.
        View row=best[0];while(row.getParent() instanceof View&&row.getParent()!=content&&row.getWidth()<content.getWidth()*.7f)row=(View)row.getParent();
        final View target=row;android.graphics.Rect place=new android.graphics.Rect(0,0,target.getWidth(),target.getHeight());content.offsetDescendantRectToMyCoords(target,place);
        scroll.smoothScrollTo(0,Math.max(0,place.centerY()-scroll.getHeight()/2));
        GradientDrawable light=new GradientDrawable();light.setColor(ControlStyle.RED);light.setCornerRadius(host.dp(14));light.setAlpha(0);
        android.graphics.drawable.Drawable before=target.getForeground();target.setForeground(light);
        android.animation.ValueAnimator blink=android.animation.ValueAnimator.ofInt(0,130,0,130,0,130,0);blink.setDuration(1900);blink.setStartDelay(260);
        blink.addUpdateListener(a->light.setAlpha((Integer)a.getAnimatedValue()));
        blink.addListener(new android.animation.AnimatorListenerAdapter(){@Override public void onAnimationEnd(android.animation.Animator done){target.setForeground(before);}});
        blink.start();
        View control=firstControl(target);if(control!=null&&!isInTouchMode())control.requestFocus();
    }
    private void bestLine(View view,String title,View[] best,int[] score){
        if(view==pageHeading||view==tabRow||view.getVisibility()!=VISIBLE)return;
        if(view instanceof TextView&&!SettingsCards.NOTE.equals(view.getTag())){
            CharSequence shown=((TextView)view).getText();if(shown.length()==0&&view.getContentDescription()!=null)shown=view.getContentDescription();
            int fit=SettingsSearch.fits(title,shown.toString());if(fit>score[0]){score[0]=fit;best[0]=view;}
        }
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)bestLine(((ViewGroup)view).getChildAt(i),title,best,score);
    }
    /** Scrolls the list only when the open page is out of view. */
    private void showInRail(View item){
        int top=item.getTop(),bottom=item.getBottom(),y=railScroll.getScrollY(),height=railScroll.getHeight();
        if(top<y)railScroll.scrollTo(0,Math.max(0,top-host.dp(40)));else if(bottom>y+height)railScroll.scrollTo(0,bottom-height+host.dp(12));
    }
    /** Bars are empty while their feature is off, and fill up with energy when it goes on. */
    private void powerSliders(SettingsCatalog.Page page){
        boolean on=page.feature==null||host.featureActive(page.feature);int order=0;
        for(SettingsKit.DotSlider slider:SettingsKit.sliders(content)){
            if(!on){slider.setPowered(false);continue;}
            long start=Surge.startOf(slider.name,order);
            if(start>0){order++;slider.surge(start);}else slider.setPowered(true);
        }
    }
    /** The page's own icon, name and what it is for; a Pocket feature also has its switch here. */
    private void renderHeading(SettingsCatalog.Page page){
        boolean hadFocus=pageHeading.findFocus()!=null;pageHeading.removeAllViews();
        LinearLayout.LayoutParams iconParams=new LinearLayout.LayoutParams(host.dp(56),host.dp(56));iconParams.rightMargin=host.dp(14);pageHeading.addView(picture(page.icon),iconParams);
        LinearLayout words=new LinearLayout(getContext());words.setOrientation(LinearLayout.VERTICAL);pageHeading.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        TextView name=SettingsKit.label(getContext(),page.label,22,TEXT);name.setTypeface(ControlStyle.dot(getContext()));name.setAllCaps(true);name.setLetterSpacing(.04f);words.addView(name);
        boolean used=Features.on(getContext(),page.feature);
        TextView about=SettingsKit.label(getContext(),used?page.about:page.about+" · off."+FeatureCards.cost(page.feature),13,MUTED);about.setPadding(0,host.dp(3),host.dp(8),0);words.addView(about);
        if(page.feature==null)return;
        android.widget.Switch toggle=FeatureCards.toggle(host,pageHeading,page.label,host.featureActive(page.feature),on->{
            if(on)Surge.page();else Surge.stop();host.setFeatureActive(page.feature,on);powerSliders(page);});
        if(hadFocus)toggle.requestFocus();
    }
    private android.graphics.drawable.GradientDrawable pill(int color,int stroke){
        android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();shape.setColor(color);shape.setCornerRadius(host.dp(22));
        if(stroke!=0)shape.setStroke(Math.max(1,host.dp(2)),stroke);return shape;
    }

    /** After choosing a topic the D-pad moves through its settings; left goes back to the list. */
    private void enterPage(){
        enterOnKey=false;
        for(int i=1;i<content.getChildCount();i++){
            View child=content.getChildAt(i),target=child==tabRow?null:firstControl(child);
            if(target==null)continue;
            // After a tap Android is in touch mode, where a control only takes focus when it says so.
            boolean touch=target.isFocusableInTouchMode();target.setFocusableInTouchMode(true);boolean taken=target.requestFocus();target.setFocusableInTouchMode(touch);
            if(taken)return;
        }
        content.requestFocus(View.FOCUS_DOWN);
    }
    private static View firstControl(View view){
        if(view.getVisibility()!=VISIBLE)return null;
        if(view.isFocusable()&&view.isEnabled()&&(view.isClickable()||view instanceof SettingsKit.DotSlider))return view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){View found=firstControl(((ViewGroup)view).getChildAt(i));if(found!=null)return found;}
        return null;
    }
    /** A topic was opened with a finger: the next D-pad press starts inside its page. */
    private boolean enterOnKey;
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(stickPress(event))return true;
        if(enterOnKey&&event.getAction()==KeyEvent.ACTION_DOWN&&(event.getKeyCode()==KeyEvent.KEYCODE_DPAD_DOWN||event.getKeyCode()==KeyEvent.KEYCODE_DPAD_UP||event.getKeyCode()==KeyEvent.KEYCODE_DPAD_RIGHT)){enterPage();UiFeedback.key(this,event);return true;}
        if(ControllerTestView.key(event))return true;
        if(DashboardInputPolicy.strayButton(event.getKeyCode())&&!DashboardInputPolicy.recordingShortcut())return true;
        UiFeedback.key(this,event);
        if(!host.homeMode()&&host.touchOnlyEnabled()&&DashboardInputPolicy.navigationKey(event.getKeyCode())
                &&(event.isFromSource(android.view.InputDevice.SOURCE_GAMEPAD)||event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK))
                &&!(host.inlineShortcutEditor!=null&&host.inlineShortcutEditor.isCapturing()))return true;
        int key=event.getKeyCode();
        if(key==KeyEvent.KEYCODE_BUTTON_B||key==KeyEvent.KEYCODE_BACK){
            if(event.getAction()==KeyEvent.ACTION_DOWN){if(event.getRepeatCount()==0)backKeys.add(key);return true;}
            if(event.getAction()==KeyEvent.ACTION_UP){boolean owned=backKeys.remove(key);if(owned&&!event.isCanceled()){
                if(host.inlineShortcutEditor!=null&&host.inlineShortcutEditor.cancelPending())return true;
                if(key==KeyEvent.KEYCODE_BACK&&imeVisible()&&findFocus() instanceof android.widget.EditText){
                    InputMethodManager input=(InputMethodManager)getContext().getSystemService(Context.INPUT_METHOD_SERVICE);if(input!=null)input.hideSoftInputFromWindow(getWindowToken(),0);
                }else host.exitSettingsPage();
            }return true;}
            return true;
        }
        if(key==KeyEvent.KEYCODE_BUTTON_A||key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER){
            if(host.inlineShortcutEditor!=null&&host.inlineShortcutEditor.isCapturing())return super.dispatchKeyEvent(event);
            if(event.getAction()==KeyEvent.ACTION_DOWN){
                if(event.getRepeatCount()==0)activationKeys.add(key);
                else if(activationKeys.contains(key)&&event.getEventTime()-event.getDownTime()>=450){View focused=findFocus();if(focused!=null&&focused.isLongClickable()&&focused.isEnabled()){activationKeys.remove(key);focused.performLongClick();}}
                return true;}
            if(event.getAction()==KeyEvent.ACTION_UP){boolean owned=activationKeys.remove(key);View focused=findFocus();if(owned&&!event.isCanceled()&&focused!=null&&focused.isShown()&&focused.isEnabled()){
                // Holding A on something that has a hold action (theme previews) does that instead.
                if(focused.isLongClickable()&&event.getEventTime()-event.getDownTime()>=450){focused.performLongClick();return true;}
                if(focused.isClickable()){UiFeedback.pressed(focused);boolean topic=categoryViews.containsValue(focused);focused.performClick();if(topic)enterPage();}}return true;}
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private boolean imeVisible(){
        if(android.os.Build.VERSION.SDK_INT>=30){WindowInsets insets=getRootWindowInsets();return insets!=null&&insets.isVisible(WindowInsets.Type.ime());}
        return false;
    }

    private static final class BackButton extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        BackButton(Context context){super(context);setFocusable(true);setFocusableInTouchMode(false);setClickable(true);StateListDrawable states=new StateListDrawable();android.graphics.drawable.GradientDrawable focused=new android.graphics.drawable.GradientDrawable();focused.setShape(android.graphics.drawable.GradientDrawable.OVAL);focused.setColor(ControlStyle.ELEVATED);focused.setStroke(Math.max(1,Math.round(2*getResources().getDisplayMetrics().density)),ControlStyle.RED);android.graphics.drawable.GradientDrawable pressed=new android.graphics.drawable.GradientDrawable();pressed.setShape(android.graphics.drawable.GradientDrawable.OVAL);pressed.setColor(ControlStyle.ELEVATED);android.graphics.drawable.GradientDrawable normal=new android.graphics.drawable.GradientDrawable();normal.setColor(0x00000000);states.addState(new int[]{android.R.attr.state_focused},focused);states.addState(new int[]{android.R.attr.state_pressed},pressed);states.addState(new int[]{},normal);setBackground(states);paint.setColor(ControlStyle.TEXT);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(getResources().getDisplayMetrics().density*1.8f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float d=getResources().getDisplayMetrics().density,cx=getWidth()/2f,cy=getHeight()/2f;Path path=new Path();path.moveTo(cx+d*5,cy);path.lineTo(cx-d*4,cy);path.moveTo(cx-d*4,cy);path.lineTo(cx+d,cy-d*5);path.moveTo(cx-d*4,cy);path.lineTo(cx+d,cy+d*5);canvas.drawPath(path,paint);}
    }
}
