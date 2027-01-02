package com.sleekkeyboard.app;
import android.Manifest;import android.app.Activity;import android.app.AlertDialog;import android.app.AppOpsManager;import android.content.*;
import android.content.pm.ApplicationInfo;import android.content.pm.PackageManager;import android.content.pm.ResolveInfo;import android.content.res.ColorStateList;import android.graphics.*;import android.graphics.drawable.GradientDrawable;
import android.database.Cursor;import android.database.sqlite.SQLiteDatabase;import android.net.Uri;import android.os.Build;import android.os.Bundle;import android.os.Handler;import android.os.Looper;import android.provider.Settings;import android.text.Editable;import android.text.TextUtils;import android.text.TextWatcher;
import android.view.Gravity;import android.view.View;import android.view.WindowInsets;import android.graphics.Insets;import android.view.inputmethod.InputMethodInfo;import android.view.inputmethod.InputMethodManager;import android.widget.*;
import java.util.*;
public class MainActivity extends Activity{
 LinearLayout root;TextView status;String tab="Home";String themeCat="All";String themeQuery="";
 boolean rootBusy=false;String rootMessage="";String selectedIme="";String rulePackageDraft="";
 java.util.List<ImeItem> imeCache=null;String rootCardError="";
 java.util.List<RootTools.ThemeCandidate> pendingThemes=new ArrayList<>();
 java.util.List<RootTools.DictEntry> pendingDict=new ArrayList<>();String pendingDictSource="";
 static final int REQ_THEME_FILE=4101,REQ_DICT_FILE=4102,REQ_BACKUP_EXPORT=4103,REQ_BACKUP_IMPORT=4104,REQ_MODULE_ZIP=4105,REQ_ROOT_DATA_BACKUP=4106;
 String patchQuery="";String expandedPatch="";java.util.HashSet<String> openSections=new java.util.HashSet<>(java.util.Arrays.asList("Autocorrect"));String openDropdown="";ScrollView pageScroll;String builtTab=null;HashMap<String,Integer> scrollByTab=new HashMap<>();LinearLayout previewHolder;int[] previewCol;boolean building=false,wantSearchFocus=false;String scrollToTag=null;View animStudioCard=null;Handler handler=new Handler();Runnable searchRun;
 int dp(float v){return(int)(v*getResources().getDisplayMetrics().density);}
 GradientDrawable glass(int fill,int stroke,float r){GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(r));g.setStroke(dp(1),stroke);return g;}
 GradientDrawable fill(int c,float r){GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(dp(r));return g;}
 // Sleek primary gradient: pink #FF6BCE -> violet #A86BFF (Figma tokens).
 GradientDrawable gradient(float r){GradientDrawable g=new GradientDrawable(
  GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xFFFF6BCE,0xFFA86BFF});
  g.setCornerRadius(dp(r));return g;}
 int alpha(int c,int a){return Color.argb(a,Color.red(c),Color.green(c),Color.blue(c));}
 int onAccent(int c){return AppearanceTools.readableLabel(c,0xFFFFFFFF);}
 protected void onCreate(Bundle b){super.onCreate(b);Prefs.designPreset(this);installErrorLog();
  try{String t=getIntent()!=null?getIntent().getStringExtra("tab"):null;
   if(t!=null)tab=t;}catch(Exception ignored){}
  build();}
 protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);
  try{String t=i!=null?i.getStringExtra("tab"):null;
   if(t!=null)tab=t;}catch(Exception ignored){}
  build();}
 // Dev error log: record uncaught crashes (capped) for the Dev tab,
 // then hand off to the original handler. Nothing leaves the phone.
 static boolean errorLogInstalled=false;
 void installErrorLog(){
  if(errorLogInstalled)return;errorLogInstalled=true;
  final Thread.UncaughtExceptionHandler prev=Thread.getDefaultUncaughtExceptionHandler();
  final Context app=getApplicationContext();
  Thread.setDefaultUncaughtExceptionHandler((t,e)->{
   try{
    String old=Prefs.sp(app).getString("devErrorLog","");
    String entry=new java.util.Date()+" "+t.getName()+"\n"+RootTools.plainError(e);
    String next=entry+"\n---\n"+(old==null?"":old);
    if(next.length()>8000)next=next.substring(0,8000);
    Prefs.sp(app).edit().putString("devErrorLog",next).commit();
   }catch(Throwable ignored){}
   if(prev!=null)prev.uncaughtException(t,e);
  });
 }
 void copyText(String label,String value){
  try{ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
   if(cm!=null){cm.setPrimaryClip(ClipData.newPlainText(label,value));toast("copied");}}
  catch(Exception e){toast(e.getMessage());}
 }
 protected void onResume(){super.onResume();build();}
 static final String[][] SETTINGS={
 {"Theme","Frosted Glass","patch_frosted","0","see-through keys and panel, slider in its options"},
 {"Theme","Monet (Material You)","patch_monet","0","whole palette from your wallpaper colors, rides on any theme"},
 {"Theme","Mechanical Keycaps","patch_mech","1","3d caps with side walls + matte texture that sink when tapped. 17 profiles, studio below"},
 {"Theme","RGB Backlight","patch_rgb","1","12 gaming effects bleeding around the caps, 24 colors, studio below"},
 {"Theme","RGB Smooth Fade","patch_rgb_smooth_fade","1","rgb colors and glow edges melt between frames instead of popping. off = raw stepped effects"},
 {"Theme","Caps Lock Light","patch_caps_light","1","little led on shift: accent = shift, green = caps lock"},
 {"Theme","Animated Key Entrance","patch_mech_entrance","1","keys rise in staggered when the keyboard opens"},
 {"Theme","3D Keycaps (old)","patch_3d_keys","0","colored extruded key depth even when idle, 3d presets press deeper"},
 {"Theme","AMOLED Dark","patch_amoled","0","true black on any theme, no fake gray"},
 {"Theme","Rounded Keyboard Panel","patch_rounded_panel","1","round corners, slider does it"},
 {"Theme","Key Shape Selection","patch_key_shape","1","corner slider shapes the keys too"},
 {"Theme","Key Borders","patch_borders","0","off = clean gboard-style keys, on = thin borders"},
 {"Theme","Spacebar Text / Icon","patch_space_logo","1","15 animated presets, icon, custom text, or blank — options inside"},
 {"Toolbar & hub","Gboard Toolbar (idle icons)","patch_gboard_toolbar","1","nothing typed = emoji/clipboard/settings/voice icons like gboard now. start typing and suggestions take the strip"},
 {"Prediction & dictionary","Personal Dictionary Shortcuts","patch_personal_shortcuts","1","add a word + shortcut in your dictionary below: omw expands to on my way on space, like gboard personal dictionary"},
 {"Toolbar & hub","One-Button Hub Toolbar","patch_hub_toolbar","1","one ✦ button opens clips, emoji, snippets, tools and settings. off = pinned toolbar buttons"},
 {"Toolbar & hub","Second Toolbar Row","patch_second_toolbar","0","edit row just stays there"},
 {"Toolbar & hub","Toolbar Icon Count","patch_toolbar_count","1","how many toolbar icons, slider in its options"},
 {"Glide typing","Glide Typing","glide","1","swipe through the letters"},
 {"Prediction & dictionary","Suggestions","suggestions","1","word guesses up top"},
 {"Autocorrect","Autocorrect","patch_autocorrect","1","teh→the on space. backspace right after = undo. never in passwords/emails/urls"},
 {"Prediction & dictionary","Learn My Words","patch_learn_words","1","type it twice, it learns it. stays on your phone"},
 {"Prediction & dictionary","Remember Emails","patch_learn_emails","1","frequent emails suggested in the top bar and in email/username login fields, tap to insert. never learned from password fields. manage below in your dictionary"},
 {"Autocorrect","Spell Shorthand Out","patch_expand","1","ur becomes your or you're by context. rn becomes right now, pls becomes please, and so on"},
 {"Prediction & dictionary","Typed Word in Top Bar","patch_typed_word","1","your typed word sits in the top bar. tap it to add it to your dictionary, hold it to remove it"},
 {"Advanced","Password Manager Inline Autofill","patch_autofill_inline","1","1password/bitwarden/google/proton chips above the keys. off = old menu. i never see your passwords"},
 {"Preferences","Number Row","numberRow","0","numbers just stay up top"},
 {"Typing aids","Touch & Hold Numbers","patch_long_numbers","1","hold top row = numbers/symbols"},
 {"Typing aids","Hide Long-Press Accents","patch_hide_accents","0","hide the little hints on keys"},
 {"Typing aids","Up-Flick Uppercase","patch_upflick","1","flick up = capital"},
 {"Autocorrect","Auto-Capitalize Sentences","patch_autocap","1","capital after . ! ? and at the start"},
 {"Autocorrect","Double-Space Period","patch_double_space","1","double space = period"},
 {"Autocorrect","Keep Manual Capitals","patch_keep_caps","1","guesses keep your capitals how you typed them"},
 {"Autocorrect","Grammar Check (lite)","patch_grammar","1","calls out double words up top"},
 {"Typing aids","Simple Calculator","patch_calculator","1","type 12+3, tap =15, done"},
 {"Typing aids","Text Expander / Snippets","patch_snippets","1",";date ;time ;sig ;clip and yours"},
 {"Typing aids","Custom Symbols","patch_custom_symbols","1","★♥♪ arrows tucked in the =\\< page, ?123 stays clean"},
 {"Preferences","Keypress Vibration Intensity","vibrate","1","how hard it buzzes, slider in its options"},
 {"Preferences","Keypress Sound","patch_sound","0","clicky keys"},
 {"Preferences","Key Popup Preview","patch_popup","1","big letter pops up when you press"},
 {"Clipboard","Clipboard Enhancements","patch_clip_enhance","1","clip history, only on your phone"},
 {"Clipboard","Longer Clipboard History","patch_clip_long","1","keep more clips, max 100"},
 {"Clipboard","Pinned Clipboard","patch_clip_pin","1","★ pin the ones you use a lot"},
 {"Clipboard","Paste Plain Text Chip","patch_paste_plain","1","paste without the weird formatting"},
 {"Toolbar & hub","Toolbar Editing Buttons","patch_toolbar_edit","1","select/copy/cut/paste buttons"},
 {"Editing & gestures","Long-Press Editing Shortcuts","patch_long_edit","1","hold a/c/x/v/z = all/copy/cut/paste/undo"},
 {"Editing & gestures","Shift+Backspace Forward Delete","patch_fwd_del","1","shift + ⌫ eats forward"},
 {"Editing & gestures","Free Cursor (space swipe)","patch_free_cursor","1","swipe space = move cursor"},
 {"Editing & gestures","Cursor Trackpad","patch_trackpad","0","drag space like a trackpad"},
 {"Editing & gestures","Swipe Down Space to Hide","patch_swipe_hide","0","swipe space down = keyboard gone"},
 {"Editing & gestures","Swipe Down to Dismiss","patch_swipe_dismiss","1","swipe toolbar down = keyboard gone"},
 {"Voice typing","Voice Typing Button","patch_voice","1","mic button, phone does the listening"},
 {"Voice typing","Beep When Voice Stops","patch_voice_beep","0","little beep when voice stops"},
 {"Voice typing","Voice Auto-Punctuation","patch_voice_punct","1","voice gets capitals and periods"},
 {"Voice typing","Compact Voice Toolbar","patch_voice_compact","0","mic up front, guesses hidden"},
 {"Advanced","Incognito Toggle","patch_incognito","0","no history, no guesses while on"},
 {"Advanced","Always Incognito","patch_always_incognito","0","incognito every time, no asking"},
 {"Emoji","Emoji Panel","patch_emoji","1","emoji panel, swipe through them"},
 {"Emoji","Favemoji (pinned row)","patch_favemoji","1","★ your favorites on top"},
 {"Preferences","Split Keyboard","patch_split","0","split down the middle, gap slider"},
 {"Languages & layout","Full Keyboard Row","patch_full_row","0","esc/tab/ctrl/arrows row"},
 {"Preferences","Accessibility Large Keys","patch_accessibility","0","bigger keys, bigger text"},
 {"Preferences","One-Hand Mode","patch_onehand","1","shrink it left or right"},
 {"Preferences","Custom Keyboard Height","patch_custom_height","1","height slider, way past stock"},
 {"Advanced","Backup & Restore","patch_backup","1","export and import your setup, copy-paste style, in its options"},
 {"Prediction & dictionary","Next-Word Prediction","patch_prediction","1","guesses the next word after space, like thank → you. tap options for the rest of prediction"},
 {"Clipboard","Clipboard on Toolbar","patch_clip_toolbar","1","clipboard button stays on the toolbar, tap for history and pins"},
 {"Clipboard","Quick Paste Chip","patch_quick_paste","1","copy something and a paste chip pops up in the top bar, tap it and it pastes. hold it to dismiss"},
 {"Toolbar & hub","Toolbar Quick Actions (⋯)","patch_toolbar_menu","1","the ⋯ button opens select, copy, cut, paste, cursor and settings"},
 {"Languages & layout","Layouts (QWERTZ/AZERTY/Dvorak/Colemak)","patch_layouts","1","pick in its options, globe key cycles them"},
 {"Languages & layout","Numeric Keypad","patch_numpad","1","123 pad in the ⋯ menu"},
 {"Preferences","Floating / Resize","patch_floating","0","shrink the width and lift it off the bottom, sliders in options"},
 {"Preferences","Landscape Height","patch_land_height","1","sideways gets its own height slider"},
 {"Editing & gestures","Swipe Backspace = Delete Word","patch_swipe_delete","1","slide left from ⌫, word gone"},
 {"Editing & gestures","Accelerating Backspace","patch_fast_backspace","1","hold ⌫ and it speeds up smooth the longer you hold it, like gboard. off = steady repeat"},
 {"Editing & gestures","Undo / Redo Buttons","patch_undo_redo","1","in the ⋯ menu, second page"},
 {"Editing & gestures","Text Tools (case)","patch_text_tools","1","AA / aa / Aa on selected text or your word, ⋯ menu"},
 {"Autocorrect","Smart Punctuation","patch_smart_punct","1","curly quotes, em dash, ellipsis, automatically"},
 {"Autocorrect","Auto-Space After Punctuation","patch_auto_space_punct","0","space after . , ! ? for you"},
 {"Emoji","Emoji Categories + Recents","patch_emoji_cats","1","faces, hearts, animals, food, stuff, plus recents"},
 {"Emoji","Kaomoji / ASCII Faces","patch_kaomoji","1","( ^_^ ) and friends, ⋯ menu"},
 {"Prediction & dictionary","Emoji Prediction","patch_emoji_predict","1","type fire, get the fire emoji up top"},
 {"Clipboard","Clip Order + Preview Labels","patch_clip_labels","1","numbered clips, easier to eyeball"},
 {"Clipboard","Clipboard Retention","patch_clip_retention","1","clips expire after the hours you set, pins stay"},
 {"Voice typing","Voice Punctuation Commands","patch_voice_commands","1","say period, comma, new line while dictating"},
 {"Glide typing","Glide Trail","patch_glide_trail","1","see the line your finger draws"},
 {"Theme","Custom Accent Color","patch_custom_accent","0","your accent on any theme, palette in themes + its options"},
 {"Prediction & dictionary","Per-App Suggestions Off","patch_per_app","1","⋯ menu kills suggestions just in that app"},
 {"Languages & layout","Globe / Layout Key","patch_globe","0","globe key swaps layouts from the bottom row"},
 {"Toolbar & hub","Toolbar Order","patch_toolbar_order","1","clipboard first, emoji first, or mic first, in its options"},
 {"Theme","Key Press Animations","patch_key_anim","1","23 presets with color modes, dropdown + live demo below"},
 {"Theme","Animation on Toolbar","patch_anim_toolbar","1","toolbar and prediction pills animate too"},
 {"Theme","Release Animation","patch_anim_release","1","keys settle back instead of snapping off"},
 {"Preferences","Hold Space = Keyboard Picker","patch_space_long_picker","0","off by default so a slow space tap always types a space. on = hold space opens picker"},
 {"Autocorrect","Block Reverted Corrections","patch_block_reverted","1","backspace-undo a fix and that fix stays blocked"},
 {"Autocorrect","Correct on Space","patch_correct_on_space","1","off = space never replaces your word, punctuation still fixes. suggestions stay"},
 {"Autocorrect","Auto-Protect Spelled-Out Words","patch_auto_protect","1","edit a word letter by letter, undo a fix, or type a name mid-sentence and it stays exactly as typed"},
 {"Advanced","Dev Tab","showDevTab","0","diagnostics, overlays, test bench and safe mode. hide it here or in the tab itself"},
 {"Theme","Uppercase Key Labels","patch_upper_labels","0","letters always wear capitals, typing stays normal"},
 };

 void build(){
  building=true;imeCache=null;
  // keep your place: rebuilding the whole page used to dump you back
  // at the top every time a submenu opened. remember scroll per tab.
  if(pageScroll!=null&&builtTab!=null)scrollByTab.put(builtTab,pageScroll.getScrollY());
  int[] col=Prefs.colors(this);
  ScrollView sv=new ScrollView(this);sv.setBackgroundColor(col[0]==0?0xFF000000:col[0]);
  sv.setFillViewport(true);
  root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  root.setPadding(dp(16),dp(16),dp(16),dp(44));sv.addView(root);
  root.addView(banner(col));
  root.addView(nav(col));
  if(tab.equals("Root")&&!Prefs.b(this,"showRootTab",false))tab="Home";
  if(tab.equals("Dev")&&!Prefs.b(this,"showDevTab",false))tab="Home";
  if(tab.equals("Home"))home(col);else if(tab.equals("Themes"))themes(col);
  else if(tab.equals("Root")){try{rootTab(col);}catch(Throwable t){rootErrorCard("root tab",t,col);}}
  else if(tab.equals("Dev")){try{devTab(col);}catch(Throwable t){rootErrorCard("dev tab",t,col);}}
  else settings(col);
  root.addView(footer(col));
  setContentView(sv);pageScroll=sv;builtTab=tab;building=false;
  if("animStudio".equals(scrollToTag)&&animStudioCard!=null){
   scrollToTag=null;final View target=animStudioCard;
   // The studio lives below the Theme section; without this the
   // "open animation studio" buttons rebuilt the same page at the
   // same scroll position and looked dead.
   sv.post(()->sv.smoothScrollTo(0,Math.max(0,target.getTop()-dp(12))));
   return;
  }
  scrollToTag=null;
  final int restoreY=scrollByTab.containsKey(tab)?scrollByTab.get(tab):0;
  if(restoreY>0){
   // restore after layout but before the first draw, so there's no
   // visible jump from the top
   sv.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener(){
    public boolean onPreDraw(){
     sv.getViewTreeObserver().removeOnPreDrawListener(this);
     sv.scrollTo(0,restoreY);return true;
    }});
  }
 }
 // ---------- Banner ----------
 class AnimDemoView extends View{
  int[] col;long t0=System.currentTimeMillis();
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  final RectF r=new RectF(),under=new RectF();
  final Path clipPath=new Path();
  boolean running=false;
  AnimDemoView(int[] c){super(MainActivity.this);col=c;}
  protected void onAttachedToWindow(){super.onAttachedToWindow();running=true;postInvalidateDelayed(33);}
  protected void onDetachedFromWindow(){running=false;super.onDetachedFromWindow();}
  protected void onWindowVisibilityChanged(int v){
   super.onWindowVisibilityChanged(v);
   running=v==VISIBLE;
   if(running)postInvalidateDelayed(33);
  }
  protected void onDraw(Canvas cv){
   int w=getWidth(),h=getHeight();
   if(w==0||h==0)return;
   if(!getLocalVisibleRect(new Rect())){postInvalidateDelayed(300);return;}
   int style=Math.max(0,Math.min(22,Prefs.i(MainActivity.this,"animStyle",0)));
   int cmode=Math.max(0,Math.min(3,Prefs.i(MainActivity.this,"animColorMode",0)));
   int speed=Math.max(25,Math.min(300,Prefs.i(MainActivity.this,"animSpeed",200)));
   float inten=Math.max(0,Math.min(200,Prefs.i(MainActivity.this,"animIntensity",100)))/100f;
   float glow=Math.max(0,Math.min(200,Prefs.i(MainActivity.this,"animGlow",100)))/100f;
   long dur=AppearanceTools.animDurationMs(speed);
   int cycle=(int)((System.currentTimeMillis()-t0)/dur/3);
   float phase=((System.currentTimeMillis()-t0)%(dur*3))/(float)dur;
   float prog=phase<1?phase:(phase<2?1f:Math.max(0,3-phase));
   float e=AppearanceTools.easeOut(prog);
   String[] keys={"S","L","E","E","K"};
   float kw=Math.min(dp(64),(w-dp(40))/5f),kh=dp(56),gap=dp(8);
   float total=keys.length*kw+(keys.length-1)*gap,x0=(w-total)/2,y0=h/2-kh/2;
   for(int i=0;i<keys.length;i++){
    r.set(x0+i*(kw+gap),y0,x0+i*(kw+gap)+kw,y0+kh);
    boolean hot=i==2&&style!=12&&Prefs.b(MainActivity.this,"patch_key_anim",true);
    int accent=col[5];
    if(cmode==1)accent=Prefs.i(MainActivity.this,"animColor",0xFFA78BFA);
    else if(cmode==2||style==9)accent=AppearanceTools.hsv((System.currentTimeMillis()/6f+r.centerX()/4f)%360f,0.75f,1f);
    else if(cmode==3||style==14||style==16)accent=AppearanceTools.paletteStepColor(Prefs.ANIM_PALETTES[Math.max(0,Math.min(Prefs.ANIM_PALETTES.length-1,Prefs.i(MainActivity.this,"animPalette",0)))],cycle);
    if(style==15)accent=AppearanceTools.hsv(Math.floorMod(keys[i].hashCode()*47+(int)(r.centerX()/3f),360),0.72f,1f);
    if(hot){
     if(style==0||style==8||style==13||style==16){
      float sc=1+(style==8?0.14f:style==0?0.08f:0.05f)*inten*e;
      r.inset(-r.width()*(sc-1)/2,-r.height()*(sc-1)/2);}
     else if(style==3){r.inset(-r.width()*0.03f*inten*e,r.height()*0.09f*inten*e);r.offset(0,dp(1.5f)*inten*e);}
     else if(style==4)r.offset(0,-dp(4)*inten*e);
     else if(style==6)r.offset(0,-dp(3)*inten*e);
     else if(style==17)r.offset(0,-dp(1.5f)*inten*e);
     else if(style==5){float sc=1+0.11f*inten*e;r.inset(-r.width()*(sc-1)/2,-r.height()*(sc-1)/2);}
    }
    if(hot&&style==17){
     cv.save();under.set(r);under.inset(-dp(7),-dp(6));cv.clipRect(under);
     p.setStyle(Paint.Style.FILL);p.setShader(null);
     for(int layer=3;layer>=1;layer--){
      under.set(r);float grow=dp(3.5f)*layer*inten*e;
      under.inset(-grow,-grow*0.8f);
      p.setColor(accent);p.setAlpha((int)(52*glow*e/layer));
      cv.drawRoundRect(under,dp(14)+grow,dp(14)+grow,p);}
     cv.restore();}
    p.setStyle(Paint.Style.FILL);p.setShader(null);
    int fill=hot?col[2]:col[1];
    if(hot&&style==10)fill=AppearanceTools.blendOver(accent,col[1],(int)(90+120*e));
    if(hot&&(style==13||style==15||style==16||style==18))
     fill=AppearanceTools.blendOver(accent,col[1],(int)((style==18?120:215)*e*Math.min(1f,inten)));
    if(hot&&style==17)fill=AppearanceTools.blendOver(accent,col[1],(int)(110*e));
    p.setColor(fill);
    if(hot&&style==7)p.setAlpha((int)(120+135*e));
    if(hot&&style==14){
     int c2=AppearanceTools.paletteStepColor(Prefs.ANIM_PALETTES[Math.max(0,Math.min(Prefs.ANIM_PALETTES.length-1,Prefs.i(MainActivity.this,"animPalette",0)))],cycle+1);
     float shift=r.width()*(1-e);
     p.setShader(new LinearGradient(r.left-shift,r.top,r.right-shift,r.bottom,new int[]{accent,c2},null,Shader.TileMode.CLAMP));
     p.setAlpha((int)(230*e));cv.drawRoundRect(r,dp(14),dp(14),p);p.setShader(null);
     fill=AppearanceTools.blendOver(accent,col[1],160);
    }else cv.drawRoundRect(r,dp(14),dp(14),p);
    p.setAlpha(255);
    if(hot&&(style==1||style==2)){
     cv.save();clipPath.reset();clipPath.addRoundRect(r,dp(14),dp(14),Path.Direction.CW);cv.clipPath(clipPath);
     p.setColor(accent);p.setAlpha(Math.min(255,(int)(110*glow*(1-e)+30)));
     cv.drawCircle(r.centerX(),r.centerY(),(float)Math.hypot(r.width(),r.height())/2*e*(0.4f+0.6f*inten),p);
     p.setAlpha(255);cv.restore();}
    if(hot&&style==18){
     cv.save();under.set(r);under.inset(-dp(16),-dp(14));cv.clipRect(under);
     for(int j=0;j<10;j++){double ang=j*36*Math.PI/180.0;
      float dist=(dp(10)+dp(20)*inten)*e;
      p.setColor(AppearanceTools.paletteStepColor(Prefs.ANIM_PALETTES[Math.max(0,Math.min(Prefs.ANIM_PALETTES.length-1,Prefs.i(MainActivity.this,"animPalette",0)))],cycle+j));
      p.setAlpha(Math.min(255,(int)(230*(1-prog)*Math.min(1f,glow))));
      cv.drawCircle(r.centerX()+(float)Math.cos(ang)*dist,r.centerY()+(float)Math.sin(ang)*dist*0.72f,dp(2.4f)*(1-prog*0.5f),p);}
     p.setAlpha(255);cv.restore();}
    if(hot&&(style==0||style==2||style==9||style==10||style>=13)){
     p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(accent);
     p.setAlpha(Math.min(255,(int)((90+120*Math.min(1f,glow))*e)));
     cv.drawRoundRect(r,dp(14),dp(14),p);p.setAlpha(255);p.setStyle(Paint.Style.FILL);}
    p.setColor(hot?AppearanceTools.readableLabel(fill,col[3]):col[3]);
    p.setTextSize(dp(20));p.setTextAlign(Paint.Align.CENTER);
    p.setTypeface(Prefs.typeface(MainActivity.this,true));
    cv.drawText(keys[i],r.centerX(),r.centerY()+dp(7),p);
   }
   p.setColor(col[4]);p.setTextSize(dp(11));p.setTypeface(Prefs.typeface(MainActivity.this,false));
   cv.drawText(ANIM_NAMES[style]+"  •  "+speed+"% speed  •  glow "+Prefs.i(MainActivity.this,"animGlow",100)+"%",w/2,h-dp(10),p);
   if(running&&isShown())postInvalidateDelayed(33);
  }
 }
 class BannerView extends View{
  int[] col;BannerView(int[] c){super(MainActivity.this);col=c;}
  protected void onDraw(Canvas cv){
   int w=getWidth(),h=getHeight();float r=dp(28);
   Path clip=new Path();clip.addRoundRect(new RectF(0,0,w,h),r,r,Path.Direction.CW);cv.clipPath(clip);
   Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   p.setShader(new LinearGradient(0,0,w,h,new int[]{0xFF07030F,0xFF1B0F38,0xFF2A1450,0xFF0B0618},new float[]{0,.45f,.75f,1},Shader.TileMode.CLAMP));
   cv.drawRect(0,0,w,h,p);p.setShader(null);
   // stars (deterministic)
   Random rnd=new Random(42);
   for(int i=0;i<90;i++){int x=rnd.nextInt(w),y=rnd.nextInt((int)(h*.72f));int a=40+rnd.nextInt(180);
    p.setColor(Color.argb(a,255,255,255));cv.drawCircle(x,y,rnd.nextFloat()*1.8f+.6f,p);}
   // accent glow horizon
   p.setShader(new RadialGradient(w*.78f,h*1.05f,w*.62f,alpha(col[5],150),0x00000000,Shader.TileMode.CLAMP));
   cv.drawRect(0,0,w,h,p);p.setShader(null);
   // crescent moon
   float mx=w-dp(58),my=dp(46),mr=dp(24);
   p.setColor(0xFFF5F0FF);cv.drawCircle(mx,my,mr,p);
   p.setColor(0xFF1B0F38);cv.drawCircle(mx+dp(11),my-dp(6),mr*.88f,p);
   p.setColor(0xFFFF5CA8);cv.drawCircle(mx+dp(30),my+dp(24),dp(3),p); // pink micro-dot
   // ridge silhouette
   Path ridge=new Path();ridge.moveTo(0,h);ridge.lineTo(0,h*.82f);
   ridge.cubicTo(w*.25f,h*.70f,w*.42f,h*.90f,w*.62f,h*.80f);
   ridge.cubicTo(w*.80f,h*.71f,w*.92f,h*.84f,w,h*.78f);ridge.lineTo(w,h);ridge.close();
   p.setColor(0xCC07030F);cv.drawPath(ridge,p);
   // mini keys floating right-bottom
   String[] keys={"Q","W","E","R","T"};
   float kw=dp(30),kh=dp(26),gap=dp(5),x0=w-(kw+gap)*keys.length-dp(18),y0=h-kh-dp(16);
   p.setTextAlign(Paint.Align.CENTER);p.setTextSize(dp(11));p.setTypeface(Prefs.typeface(MainActivity.this,true));
   for(int i=0;i<keys.length;i++){float x=x0+i*(kw+gap);
    p.setColor(i==4?col[5]:0x33FFFFFF);
    cv.drawRoundRect(new RectF(x,y0,x+kw,y0+kh),dp(8),dp(8),p);
    p.setColor(i==4?onAccent(col[5]):0xFFF5F0FF);
    cv.drawText(keys[i],x+kw/2,y0+kh/2+dp(4),p);}
   // hairline rim
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor(0x33FFFFFF);
   cv.drawRoundRect(new RectF(.5f,.5f,w-.5f,h-.5f),r,r,p);p.setStyle(Paint.Style.FILL);
  }
 }
 // Animated spacebar-preset preview pill: cycles frames at the
 // preset interval, stops when detached or animation is off.
 class SpacePresetView extends View{
  int[] col;int preset;boolean selected;long t0=System.currentTimeMillis();
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  SpacePresetView(int[] c,int preset,boolean selected){
   super(MainActivity.this);col=c;this.preset=preset;this.selected=selected;}
  protected void onAttachedToWindow(){super.onAttachedToWindow();
   if(Prefs.b(MainActivity.this,"patch_space_anim",true))
    postInvalidateDelayed(AppearanceTools.spacePresetIntervalMs(preset));}
  protected void onDraw(Canvas cv){
   int w=getWidth(),h=getHeight();if(w==0||h==0)return;
   boolean animated=Prefs.b(MainActivity.this,"patch_space_anim",true);
   String frame=AppearanceTools.spacePresetFrame(preset,
    animated?System.currentTimeMillis()-t0:0,animated);
   RectF r=new RectF(dp(2),dp(2),w-dp(2),h-dp(2));
   p.setStyle(Paint.Style.FILL);p.setColor(col[1]);
   cv.drawRoundRect(r,dp(16),dp(16),p);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(selected?2:1));
   p.setColor(selected?col[5]:0x33FFFFFF);
   cv.drawRoundRect(r,dp(16),dp(16),p);p.setStyle(Paint.Style.FILL);
   p.setColor(col[3]);p.setTextAlign(Paint.Align.CENTER);
   p.setTextSize(dp(AppearanceTools.spacePresetAscii(preset)?12:13));
   p.setTypeface(AppearanceTools.spacePresetAscii(preset)
    ?Typeface.MONOSPACE:Prefs.typeface(MainActivity.this,false));
   Paint.FontMetrics fm=p.getFontMetrics();
   cv.drawText(frame,w/2f,h/2f-(fm.ascent+fm.descent)/2,p);
   if(animated&&isShown())
    postInvalidateDelayed(AppearanceTools.spacePresetIntervalMs(preset));
  }
 }
 View banner(int[] col){
  FrameLayout f=new FrameLayout(this);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(198));f.setLayoutParams(lp);
  f.addView(new BannerView(col),new FrameLayout.LayoutParams(-1,-1));
  LinearLayout tx=new LinearLayout(this);tx.setOrientation(LinearLayout.VERTICAL);
  tx.setPadding(dp(22),dp(20),dp(110),dp(18));
  FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(-1,-1);tp.gravity=Gravity.BOTTOM|Gravity.LEFT;
  tx.setLayoutParams(tp);
  TextView eye=text("SLEEKBOARD  •  SLEEK",10,alpha(col[5],255),true);eye.setLetterSpacing(.18f);tx.addView(eye);
  TextView title=text("yeah it's a keyboard.",30,0xFFF5F0FF,true);title.setPadding(0,dp(2),0,0);tx.addView(title);
  tx.addView(text("gboard vibes, my code though. "+SETTINGS.length+" settings, "+Prefs.THEME_NAMES.length+" themes, no internet for real.",12,0xFFCFC4E8,false));
  f.addView(tx);
  TextView pill=text(" v0.20.0 ",11,0xFFF5F0FF,true);pill.setBackground(glass(0x33000000,0x44FFFFFF,20));
  pill.setPadding(dp(10),dp(4),dp(10),dp(4));
  FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(-2,-2);pp.gravity=Gravity.TOP|Gravity.RIGHT;
  pp.setMargins(0,dp(14),dp(14),0);pill.setLayoutParams(pp);f.addView(pill);
  return f;
 }
 View nav(int[] col){
  LinearLayout bar=new LinearLayout(this);bar.setOrientation(LinearLayout.HORIZONTAL);
  bar.setPadding(dp(5),dp(5),dp(5),dp(5));bar.setBackground(glass(col[1],0x22FFFFFF,22));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);bar.setLayoutParams(lp);
  java.util.List<String[]> itemList=new ArrayList<>(Arrays.asList(
   new String[]{"Home","⌂ Home"},new String[]{"Settings","⚙ Settings"},new String[]{"Themes","◐ Themes"}));
  if(Prefs.b(this,"showRootTab",false))itemList.add(new String[]{"Root","♛ Root"});
  if(Prefs.b(this,"showDevTab",false))itemList.add(new String[]{"Dev","⚒ Dev"});
  String[][] items=itemList.toArray(new String[0][]);
  for(String[] it:items){
   boolean sel=it[0].equals(tab);
   Button b=new Button(this);b.setText(it[1]);b.setAllCaps(false);b.setTextSize(13);b.setTypeface(Prefs.typeface(this,sel));
   b.setTextColor(sel?0xFFFFFFFF:col[4]);
   b.setBackground(sel?gradient(17):fill(0x00000000,17));
   LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(48),1);b.setLayoutParams(bp);
   final String tt=it[0];b.setOnClickListener(v->{tab=tt;build();});bar.addView(b);
  }
  return bar;
 }
 TextView footer(int[] col){
  TextView t=text("sleekboard v0.20.0  •  vibe coded by cali + cali's musekick  •  no internet, ever",10,col[4],false);
  t.setGravity(Gravity.CENTER);t.setPadding(0,dp(26),0,0);return t;
 }
 // ---------- shared pieces ----------
 LinearLayout card(int[] col){return card(col,col[1]);}
 LinearLayout card(int[] col,int surface){
  LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);
  c.setPadding(dp(18),dp(16),dp(18),dp(16));c.setBackground(glass(surface,0x22FFFFFF,24));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);c.setLayoutParams(lp);return c;
 }
 TextView eyebrow(String s,int[] col){TextView t=text(s.toUpperCase(),10,col[5],true);t.setLetterSpacing(.16f);return t;}
 TextView h2(String s,int[] col){TextView t=text(s,19,col[3],true);t.setPadding(0,dp(2),0,dp(2));return t;}
 TextView body(String s,int[] col){return text(s,13,col[4],false);}
 void sectionHead(String eye,String title,String sub,int[] col){
  LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(22);c.setLayoutParams(lp);
  c.addView(eyebrow(eye,col));c.addView(h2(title,col));
  if(sub!=null)c.addView(body(sub,col));
  root.addView(c);
 }
 Button primary(String s,int[] col,View.OnClickListener l){
  Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(15);b.setTypeface(Prefs.typeface(this,true));
  b.setTextColor(0xFFFFFFFF);b.setBackground(gradient(18));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(54));lp.topMargin=dp(10);b.setLayoutParams(lp);
  b.setOnClickListener(l);return b;
 }
 View rowButton(String icon,String title,String sub,int[] col,View.OnClickListener l){
  LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setGravity(Gravity.CENTER_VERTICAL);
  r.setPadding(dp(16),dp(14),dp(14),dp(14));r.setBackground(glass(col[1],0x22FFFFFF,24));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(10);r.setLayoutParams(lp);
  TextView ic=text(icon,16,col[5],true);ic.setGravity(Gravity.CENTER);
  ic.setBackground(fill(alpha(col[5],36),14));
  LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(42),dp(42));ip.rightMargin=dp(13);ic.setLayoutParams(ip);r.addView(ic);
  LinearLayout tx=new LinearLayout(this);tx.setOrientation(LinearLayout.VERTICAL);
  tx.addView(text(title,15,col[3],true));
  if(sub!=null)tx.addView(text(sub,12,col[4],false));
  r.addView(tx,new LinearLayout.LayoutParams(0,-2,1));
  r.addView(text("›",20,col[4],false));
  r.setOnClickListener(l);return r;
 }
 Button chip(String s,boolean sel,int[] col,View.OnClickListener l){
  Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(12);
  b.setTypeface(Prefs.typeface(this,sel));
  b.setTextColor(sel?onAccent(col[5]):col[3]);
  b.setBackground(sel?fill(col[5],16):glass(col[1],0x22FFFFFF,16));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(48));lp.rightMargin=dp(8);b.setLayoutParams(lp);
  b.setOnClickListener(l);return b;
 }
 View chipScroll(List<String> cats,String current,int[] col,java.util.function.Consumer<String> pick){
  LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setPadding(0,dp(10),0,dp(2));
  HorizontalScrollView hsv=new HorizontalScrollView(this);hsv.setHorizontalScrollBarEnabled(false);hsv.addView(row);
  View selectedChip=null;
  for(String c:cats){final String cc=c;Button b=chip(c,c.equals(current),col,v->pick.accept(cc));
   if(c.equals(current))selectedChip=b;row.addView(b);}
  if(selectedChip!=null){final View sc=selectedChip;
   hsv.post(()->hsv.scrollTo(Math.max(0,sc.getLeft()-dp(16)),0));}
  return hsv;
 }
 // ---------- Home ----------
 void home(int[] col){
  // status hero card
  LinearLayout sc=card(col);sc.setBackground(glass(col[2],alpha(col[5],110),24));
  sc.addView(eyebrow("is it on?",col));
  status=text("",17,col[3],true);sc.addView(status);updateStatus();
  sc.addView(body(autofillStatus(),col));
  root.addView(sc);
  // setup steps
  sectionHead("setup","two taps and you're in",null,col);
  root.addView(stepCard("1","turn sleekboard on","in android keyboard settings",col,
   v->{try{startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));}catch(Exception e){toast(e.getMessage());}}));
  root.addView(stepCard("2","pick sleekboard","make it your keyboard",col,
   v->{InputMethodManager imm=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);if(imm!=null)imm.showInputMethodPicker();}));
  root.addView(rowButton("🔑","password managers","1password, bitwarden, proton, google — chips above the keys",col,v->{
   String[] actions={"android.settings.AUTOFILL_SETTINGS","android.settings.CREDENTIAL_PROVIDER"};
   boolean opened=false;
   for(String a:actions){try{startActivity(new Intent(a));opened=true;break;}catch(Exception ignored){}}
   if(!opened)toast("settings > passwords & autofill, pick your manager. chips show up on logins");}));
  root.addView(rowButton("🎙","mic for voice typing",
   checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED?"you're good ✓":"tap to allow — nothing gets stored",col,
   v->{if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)toast("mic's already on");else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},7);}));
  // stats row
  LinearLayout stats=new LinearLayout(this);stats.setOrientation(LinearLayout.HORIZONTAL);
  LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(-1,-2);slp.topMargin=dp(12);stats.setLayoutParams(slp);
  stats.addView(statCard(countOn()+"/"+SETTINGS.length,"settings on",col));
  stats.addView(statCard(""+Prefs.THEME_NAMES.length,"themes",col));
  stats.addView(statCard(Prefs.b(this,"patch_autocorrect",true)?"ON":"OFF","autocorrect",col));
  root.addView(stats);
  // quick actions grid (main page redo)
  LinearLayout qa1=new LinearLayout(this);qa1.setOrientation(LinearLayout.HORIZONTAL);
  LinearLayout.LayoutParams qlp=new LinearLayout.LayoutParams(-1,-2);qlp.topMargin=dp(12);qa1.setLayoutParams(qlp);
  qa1.addView(quickCard("⚙","settings","sections + options",col,v->{tab="Settings";build();}));
  qa1.addView(quickCard("📋","clipboard","toolbar + pins",col,v->openSetting("Clipboard","patch_clip_toolbar")));
  qa1.addView(quickCard("🔮","prediction","next-word guesses",col,v->openSetting("Prediction & dictionary","patch_prediction")));
  root.addView(qa1);
  LinearLayout nc=card(col);nc.setBackground(glass(col[2],alpha(col[5],90),24));
  nc.addView(eyebrow("new in v0.20.0",col));nc.addView(h2("type lab is the new default",col));
  nc.addView(body("\u2022 monet actually works: reads your wallpaper colors first (some roms hand back a stock palette), stronger tint, live swatches in its options, toggling it repaints instantly.\n\u2022 default Sleek theme redone clean: true black panel, violet-glass keys you can actually see, flat gboard-style, no key shadows.\n\u2022 open animation studio buttons now scroll straight to the studio.\n\u2022 less lag: flag reads cached, demo stops drawing off-screen. installs over, settings/dictionary/emails stay.",col));
  root.addView(nc);
  // live preview + test playground
  sectionHead("test box","try it right now","instal + space  •  versoin + space  •  ur + space  •  12+3  •  ;date + space",col);
  LinearLayout pc=card(col);pc.addView(previewKeyboard(col));root.addView(pc);
  EditText test=new EditText(this);test.setHint("type here… teh, ur, 12+3, ;date");
  test.setHintTextColor(col[4]);test.setTextColor(col[3]);test.setTextSize(16);
  test.setBackground(glass(col[1],alpha(col[5],90),20));test.setPadding(dp(16),dp(14),dp(16),dp(14));
  LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,dp(84));tp.topMargin=dp(12);test.setLayoutParams(tp);root.addView(test);
  // quick actions
  sectionHead("mess with it","settings and themes","right now wearing: "+Prefs.themeName(this),col);
  root.addView(rowButton("⚙","settings","every toggle in sections, options open just that thing",col,v->{tab="Settings";build();}));
  root.addView(rowButton("✦","design presets + theme maker","wearing "+Prefs.themeName(this)+" — type lab, crystal caps, arcade deck + more",col,v->{tab="Themes";build();}));
  root.addView(rowButton("◐","themes","presets, theme maker + simple themes",col,v->{tab="Themes";build();}));
  if(Prefs.b(this,"showRootTab",false))root.addView(rowButton("♛","root","optional, off by default, no su until you tap something",col,v->{tab="Root";build();}));
  root.addView(rowButton("✨","key press animations","19 presets, color modes, palettes, live demo",col,v->openAnimStudio()));
  // gestures card
  LinearLayout gc=card(col);gc.addView(eyebrow("tricks",col));gc.addView(h2("the good stuff",col));
  gc.addView(body("• shift = capital, double tap = CAPS. shift+⌫ eats forward.\n• hold letters for numbers. hold a/c/x/v/z for edit stuff.\n• swipe space = cursor. swipe down = hide.\n• glide through letters. 📋 clips, ★ pin them. 😀 emoji, ★ favorites.\n• ;date ;time ;sig ;clip + space. 12+3, tap the answer.",col));
  root.addView(gc);
  LinearLayout rc=card(col);rc.addView(eyebrow("where this came from",col));
  rc.addView(body("looked at gboard 18.8.3 patch sets (bin0culars 32 + jasonwu 40+, plus the colorized key press effects in jasonwu forks) and rebuilt the working parts my way. google server stuff (ai writing, ocr, gif search) can't run offline so i didn't fake it.",col));
  root.addView(rc);
 }
 View quickCard(String icon,String title,String sub,int[] col,View.OnClickListener l){
  LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setGravity(Gravity.CENTER);
  c.setPadding(dp(6),dp(14),dp(6),dp(14));c.setBackground(glass(col[1],0x22FFFFFF,20));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(3);lp.rightMargin=dp(3);c.setLayoutParams(lp);
  TextView ic=text(icon,20,col[5],true);ic.setGravity(Gravity.CENTER);c.addView(ic);
  TextView t=text(title,14,col[3],true);t.setGravity(Gravity.CENTER);c.addView(t);
  TextView sb=text(sub,10,col[4],false);sb.setGravity(Gravity.CENTER);c.addView(sb);
  c.setOnClickListener(l);return c;
 }
 View stepCard(String n,String title,String sub,int[] col,View.OnClickListener l){
  LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setGravity(Gravity.CENTER_VERTICAL);
  r.setPadding(dp(16),dp(15),dp(14),dp(15));r.setBackground(glass(col[1],0x22FFFFFF,20));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(10);r.setLayoutParams(lp);
  TextView num=text(n,17,onAccent(col[5]),true);num.setGravity(Gravity.CENTER);num.setBackground(fill(col[5],22));
  LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(44),dp(44));ip.rightMargin=dp(13);num.setLayoutParams(ip);r.addView(num);
  LinearLayout tx=new LinearLayout(this);tx.setOrientation(LinearLayout.VERTICAL);
  tx.addView(text(title,16,col[3],true));tx.addView(text(sub,12,col[4],false));
  r.addView(tx,new LinearLayout.LayoutParams(0,-2,1));r.addView(text("›",20,col[4],false));
  r.setOnClickListener(l);return r;
 }
 View statCard(String big,String small,int[] col){
  LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setGravity(Gravity.CENTER);
  c.setPadding(dp(6),dp(14),dp(6),dp(14));c.setBackground(glass(col[1],0x22FFFFFF,20));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(3);lp.rightMargin=dp(3);c.setLayoutParams(lp);
  TextView b=text(big,19,col[3],true);b.setGravity(Gravity.CENTER);c.addView(b);
  TextView s=text(small,10,col[4],false);s.setGravity(Gravity.CENTER);c.addView(s);
  return c;
 }
 // Navigation snapshot for preview/dev: prefer the IME's live insets,
 // fall back to this activity's root window insets + the AOSP
 // navigation_mode setting. Never invents a gap in auto mode.
 NavTools.Snapshot navSnapshot(){
  NavTools.Snapshot ime=NavTools.lastSnapshot;
  if(ime!=null)return ime;
  int[] nav=new int[4],tap=new int[4],sys=new int[4],man=new int[4],cut=new int[4];
  try{
   WindowInsets wi=getWindow()!=null&&getWindow().getDecorView()!=null
    ?getWindow().getDecorView().getRootWindowInsets():null;
   if(wi!=null){
    if(Build.VERSION.SDK_INT>=30){
     copyNavInsets(wi.getInsets(WindowInsets.Type.navigationBars()),nav);
     copyNavInsets(wi.getInsets(WindowInsets.Type.tappableElement()),tap);
     copyNavInsets(wi.getInsets(WindowInsets.Type.systemGestures()),sys);
     copyNavInsets(wi.getInsets(WindowInsets.Type.mandatorySystemGestures()),man);
     copyNavInsets(wi.getInsets(WindowInsets.Type.displayCutout()),cut);
    }else{
     nav[0]=Math.max(0,wi.getSystemWindowInsetLeft());
     nav[1]=Math.max(0,wi.getSystemWindowInsetTop());
     nav[2]=Math.max(0,wi.getSystemWindowInsetRight());
     nav[3]=Math.max(0,wi.getSystemWindowInsetBottom());
    }
   }
  }catch(Throwable ignored){}
  int setting=NavTools.SETTING_UNKNOWN;
  try{setting=Settings.Secure.getInt(getContentResolver(),"navigation_mode",NavTools.SETTING_UNKNOWN);}
  catch(Throwable ignored){}
  return new NavTools.Snapshot(nav,tap,sys,man,cut,setting,"app",System.currentTimeMillis());
 }
 void copyNavInsets(Insets in,int[] out){
  if(in==null)return;
  out[0]=Math.max(0,in.left);out[1]=Math.max(0,in.top);
  out[2]=Math.max(0,in.right);out[3]=Math.max(0,in.bottom);
 }
 int navOverridePref(){return Math.max(0,Math.min(2,Prefs.i(this,"navModeOverride",0)));}
 int navReserveDp(NavTools.Snapshot snap){
  float density=getResources().getDisplayMetrics().density;
  return Math.round(NavTools.bottomReservePx(snap,navOverridePref(),density)/Math.max(1f,density));
 }
 String navReadout(){
  NavTools.Snapshot snap=navSnapshot();
  int override=navOverridePref();
  float density=getResources().getDisplayMetrics().density;
  int reserve=NavTools.bottomReservePx(snap,override,density);
  int userBottom=dp(Math.max(0,Prefs.i(this,"bottom",4)));
  int lift=Prefs.b(this,"patch_floating",false)?dp(Math.max(0,Prefs.i(this,"floatLift",24))):0;
  return "detected: "+NavTools.modeName(snap.detectedMode())
   +"  •  override: "+NavTools.overrideName(override)
   +"  •  effective: "+NavTools.modeName(NavTools.effectiveMode(snap.detectedMode(),override))
   +"  •  source: "+snap.source+"  •  settingMode: "+snap.settingMode
   +"\nnavBars(L,T,R,B): "+snap.navBars[0]+","+snap.navBars[1]+","+snap.navBars[2]+","+snap.navBars[3]
   +"  •  tappable: "+snap.tappable[0]+","+snap.tappable[1]+","+snap.tappable[2]+","+snap.tappable[3]
   +"\nsystemGestures: "+snap.systemGestures[0]+","+snap.systemGestures[1]+","+snap.systemGestures[2]+","+snap.systemGestures[3]
   +"  •  mandatory: "+snap.mandatoryGestures[0]+","+snap.mandatoryGestures[1]+","+snap.mandatoryGestures[2]+","+snap.mandatoryGestures[3]
   +"  •  cutout: "+snap.cutout[0]+","+snap.cutout[1]+","+snap.cutout[2]+","+snap.cutout[3]
   +"\nnav reserve: "+reserve+"px ("+Math.round(reserve/Math.max(1f,density))+"dp)"
   +"  •  your bottom offset: "+userBottom+"px"
   +"  •  floating lift: "+lift+"px"
   +"  •  effective bottom pad: "+(reserve+userBottom+lift)+"px";
 }
 int previewForce=-1;
 View previewKeyboard(int[] col,int forcePreset){
  previewForce=forcePreset;
  int preset=forcePreset>=0?forcePreset:Prefs.designPreset(this);
  if(preset==DesignTools.CLASSIC)return previewKeyboardClassic(col);
  int[] pc=preset==DesignTools.CUSTOM?Prefs.makerColors(this)
   :DesignTools.palette(preset).clone();
  if(preset!=DesignTools.CUSTOM&&Prefs.b(this,"patch_custom_accent",false)
   &&Prefs.i(this,"customAccent",0)!=0)pc[5]=Prefs.i(this,"customAccent",0);
  previewCol=col;
  LinearLayout outer=new LinearLayout(this);outer.setOrientation(LinearLayout.VERTICAL);
  outer.setBackground(glass(pc[0],0x22FFFFFF,18));
  outer.setPadding(dp(8),dp(8),dp(8),dp(8));
  LinearLayout kb=new LinearLayout(this);kb.setOrientation(LinearLayout.VERTICAL);
  kb.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
  outer.addView(kb);
  // toolbar rows, as each concept draws them (text = real actions)
  if(preset==DesignTools.TYPE_LAB){
   TextView micro=text("SUGGESTION   ────────   • TYPE LAB",9,pc[4],false);
   micro.setTypeface(Typeface.MONOSPACE);micro.setLetterSpacing(.14f);
   micro.setGravity(Gravity.CENTER);kb.addView(micro);
   kb.addView(pvRow(pc,preset,new String[][]{{"sleek","4"},{"smooth","5"},{"typing","4"},{"☺","6"},{"⚙","6"}}));
  }else if(preset==DesignTools.CRYSTAL_CAPS||preset==DesignTools.CUSTOM){
   kb.addView(pvRow(pc,preset,new String[][]{{"✦ SleekBoard","8"},{"sleek","4"},{"smooth","5"},{"typing","4"},{"☺","6"},{"⚙","6"}}));
  }else if(preset==DesignTools.ARCADE_DECK){
   kb.addView(pvRow(pc,preset,new String[][]{{"✦ SleekBoard","8"},{"sleek","4"},{"smooth","5"},{"typing","4"},{"◉","6"}}));
  }else if(preset==DesignTools.SLEEK_GLASS){
   kb.addView(pvRow(pc,preset,new String[][]{{"sleek","4"},{"smooth","5"},{"typing","4"},{"⌄","6"}}));
   kb.addView(pvRow(pc,preset,new String[][]{{"▭","6"},{"☺","6"},{"🌐","6"},{"◉","6"},{"⚙","6"},{"✦","6"}}));
  }else if(preset==DesignTools.NEON_OUTLINE){
   kb.addView(pvRow(pc,preset,new String[][]{{"sleek","4"},{"smooth","5"},{"typing","4"},{"⌄","6"}}));
   kb.addView(pvRow(pc,preset,new String[][]{{"▦ GIF","7"},{"▭ Clipboard","7"},{"◐ Themes","7"},{"◉","6"},{"⚙","6"}}));
  }else if(preset==DesignTools.MONO_MINIMAL){
   kb.addView(pvRow(pc,preset,new String[][]{{"sleek","4"},{"smooth","5"},{"typing","4"},{"⤢","6"}}));
   kb.addView(pvRow(pc,preset,new String[][]{{"▭","6"},{"☺","6"},{"◉","6"},{"⚙","6"}}));
   TextView micro=text("• SLEEKBOARD_ACTIVE",9,pc[5],false);
   micro.setTypeface(Typeface.MONOSPACE);micro.setLetterSpacing(.14f);
   kb.addView(micro);
  }else if(preset==DesignTools.STUDIO){
   LinearLayout pill=pvRow(pc,preset,new String[][]{{"▭","6"},{"◐","6"},{"☺","6"},{"(^_^)","6"},{"◉","6"}});
   GradientDrawable gd=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
    new int[]{0xFF7C3AED,0xFFFF5CA8,0xFFFF7A45});
   gd.setCornerRadius(dp(21));pill.setBackground(gd);
   LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,-2);
   pp.leftMargin=dp(36);pp.rightMargin=dp(36);pill.setLayoutParams(pp);
   kb.addView(pill);
   kb.addView(pvRow(pc,preset,new String[][]{{"sleek","4"},{"smooth","5"},{"typing","4"}}));
  }else if(preset==DesignTools.CLEAN){
   kb.addView(pvRow(pc,preset,new String[][]{{"☺","6"},{"▭","6"},{"GIF","6"},{"🌐","6"},{"◉","6"}}));
   kb.addView(pvRow(pc,preset,new String[][]{{"Recent","8"},{"😀","7"},{"❤️","7"},{"👍","7"},{"▭ Copy","7"},{"Clear","7"}}));
   kb.addView(pvRow(pc,preset,new String[][]{{"sleek","4"},{"smooth","5"},{"typing","4"}}));
  }else if(preset==DesignTools.NEON_KEYS){
   kb.addView(pvRow(pc,preset,new String[][]{{"☺","6"},{"▭","6"},{"Aa","6"},{"🌐","6"},{"◉","6"}}));
   kb.addView(pvRow(pc,preset,new String[][]{{"sleek","4"},{"smooth","5"},{"typing","4"}}));
  }
  // key rows (+ Arcade side rail)
  LinearLayout keysWrap=new LinearLayout(this);keysWrap.setOrientation(LinearLayout.HORIZONTAL);
  LinearLayout keys=new LinearLayout(this);keys.setOrientation(LinearLayout.VERTICAL);
  keys.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
  keysWrap.addView(keys);
  String[][] layouts={{"qwertyuiop","asdfghjkl","zxcvbnm"},
   {"qwertzuiop","asdfghjkl","yxcvbnm"},{"azertyuiop","qsdfghjklm","wxcvbn"},
   {"',.pyfgcrl","aoeuidhtns",";qjkxbmwvz"},{"qwfpgjluy;","arstdhneio","zxcvbkm"}};
  int li=Prefs.b(this,"patch_layouts",true)?Math.max(0,Math.min(4,Prefs.i(this,"layoutIdx",0))):0;
  java.util.List<String> rows=new ArrayList<>();
  if(Prefs.b(this,"numberRow",false)||DesignTools.forcesNumberRow(preset))rows.add("1234567890");
  rows.add(layouts[li][0]);rows.add(layouts[li][1]);rows.add("⇧"+layouts[li][2]+"⌫");
  for(String row:rows){
   String[][] cells=new String[row.length()][];
   for(int i=0;i<row.length();i++){
    char ch=row.charAt(i);
    cells[i]=new String[]{""+ch,(ch=='⇧'||ch=='⌫')?"1":"0"};
   }
   keys.addView(pvRow(pc,preset,cells));
  }
  String[][] bottom;
  if(preset==DesignTools.TYPE_LAB)bottom=new String[][]{{"?123","1"},{"space","2"},{",","1"},{"↔","3"}};
  else if(preset==DesignTools.CRYSTAL_CAPS)bottom=new String[][]{{"?123","1"},{"space","2"},{".","1"},{"➤","3"}};
  else if(preset==DesignTools.ARCADE_DECK)bottom=new String[][]{{"?123","1"},{",","1"},{"space","2"},{".","1"},{"➤","3"}};
  else if(preset==DesignTools.STUDIO||preset==DesignTools.CLEAN||preset==DesignTools.NEON_KEYS)
   bottom=new String[][]{{"?123","1"},{"space","2"},{".","1"},{"⏎","3"}};
  else bottom=new String[][]{{"?123","1"},{",","1"},{"space","2"},{".","1"},{"⏎","3"}};
  keys.addView(pvRow(pc,preset,bottom));
  if(preset==DesignTools.ARCADE_DECK){
   LinearLayout rail=new LinearLayout(this);rail.setOrientation(LinearLayout.VERTICAL);
   rail.setLayoutParams(new LinearLayout.LayoutParams(dp(44),-1));
   for(String ic:new String[]{"☺","▭","◉","⚙"}){
    TextView k=pvKey(pc,preset,ic,6);
    k.setLayoutParams(new LinearLayout.LayoutParams(-1,0,1));
    rail.addView(k);
   }
   keysWrap.addView(rail);
  }
  kb.addView(keysWrap);
  if(preset==DesignTools.TYPE_LAB){
   TextView micro=text(DesignTools.TYPE_LAB_FOOTER,9,pc[4],false);
   micro.setTypeface(Typeface.MONOSPACE);micro.setLetterSpacing(.14f);
   micro.setGravity(Gravity.CENTER);micro.setPadding(0,dp(8),0,dp(2));
   kb.addView(micro);
  }else if(preset==DesignTools.CRYSTAL_CAPS||preset==DesignTools.ARCADE_DECK){
   View strip=new View(this);
   GradientDrawable gd=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
    new int[]{0xFF7C3AED,0xFFFF3EA5,0xFF22D3EE});
   gd.setCornerRadius(dp(4));strip.setBackground(gd);
   LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(6));
   sp.topMargin=dp(8);strip.setLayoutParams(sp);kb.addView(strip);
  }
  outer.addView(text("live preview — "+DesignTools.NAMES[preset]
   +(preset==DesignTools.CUSTOM?" (theme maker)":"")
   +"  •  tap a preset below, it applies live",10,pc[4],false));
  return outer;
 }
 LinearLayout pvRow(int[] pc,int preset,String[][] cells){
  LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);
  LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(4);r.setLayoutParams(rp);
  if(cells.length==9){View sp=new View(this);sp.setLayoutParams(new LinearLayout.LayoutParams(0,1,0.45f));r.addView(sp);}
  for(String[] c:cells){
   int kind=Integer.parseInt(c[1]);
   TextView k=pvKey(pc,preset,c[0],kind);
   float w=kind==2?4.4f:kind==8?2.0f:kind==4||kind==5?2.0f
    :(c[0].equals("⇧")||c[0].equals("⌫")||c[0].equals("?123")||c[0].equals("⏎")||c[0].equals("↔")||c[0].equals("➤"))?1.5f:1f;
   LinearLayout.LayoutParams kp=new LinearLayout.LayoutParams(0,dp(kind>=4?34:38),w);
   kp.leftMargin=dp(2);kp.rightMargin=dp(2);k.setLayoutParams(kp);r.addView(k);
  }
  if(cells.length==9){View sp=new View(this);sp.setLayoutParams(new LinearLayout.LayoutParams(0,1,0.45f));r.addView(sp);}
  return r;
 }
 // kind: 0 key 1 func 2 space 3 enter 4 sugg 5 sugg-mid 6 icon 7 chip 8 brand
 TextView pvKey(int[] pc,int preset,String label,int kind){
  TextView k=text(label,kind>=4?12:14,pc[3],kind==5);
  k.setGravity(Gravity.CENTER);k.setSingleLine(true);
  if(preset==DesignTools.TYPE_LAB&&kind==0)k.setTypeface(Typeface.SERIF);
  if(preset==DesignTools.CUSTOM){
   int f=DesignTools.clampMakerFont(Prefs.i(this,"makerFont",DesignTools.MAKER_DEF_FONT));
   if(f==DesignTools.FONT_SERIF)k.setTypeface(Typeface.SERIF);
   else if(f==DesignTools.FONT_MONO)k.setTypeface(Typeface.MONOSPACE);
   else if(f==DesignTools.FONT_SANS)k.setTypeface(Typeface.SANS_SERIF);
  }
  int radius=preset==DesignTools.CUSTOM
   ?Math.max(0,Math.min(24,Prefs.i(this,"makerRadius",DesignTools.MAKER_DEF_RADIUS))):11;
  switch(preset){
   case DesignTools.TYPE_LAB: case DesignTools.MONO_MINIMAL:
    if(kind==3&&preset==DesignTools.MONO_MINIMAL){k.setBackground(fill(pc[5],10));k.setTextColor(0xFF101408);}
    else if(kind==3)k.setTextColor(pc[5]);
    else if(kind==5){k.setTextColor(pc[5]);k.setPaintFlags(k.getPaintFlags()|android.graphics.Paint.UNDERLINE_TEXT_FLAG);}
    else if(kind==4||kind==2||kind==1)k.setTextColor(pc[4]);
    break;
   case DesignTools.CRYSTAL_CAPS:
    if(kind==2){k.setBackground(fill(0xFFFFFFFF,20));k.setTextColor(0xFF23234A);}
    else if(kind==5){k.setBackground(fill(0xFFFFFFFF,17));k.setTextColor(0xFF23234A);}
    else if(kind>=4)k.setBackground(glass(alpha(0xFFFFFFFF,26),0x66FFFFFF,17));
    else k.setBackground(glass(alpha(0xFFFFFFFF,34),0x99FFFFFF,10));
    if(kind==3)k.setTextColor(0xFF7DD3FC);
    break;
   case DesignTools.ARCADE_DECK: case DesignTools.NEON_KEYS: case DesignTools.NEON_OUTLINE:
    if(kind==2&&preset==DesignTools.ARCADE_DECK){
     GradientDrawable gd=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
      new int[]{0xFFB45CFF,0xFFFF7A45});gd.setCornerRadius(dp(10));k.setBackground(gd);
    }else if(kind>=4&&preset!=DesignTools.NEON_OUTLINE){
     k.setBackground(glass(pc[1],kind==5?pc[5]:0x44FFFFFF,17));
    }else{
     int oc=kind==3?0xFF22D3EE:preset==DesignTools.NEON_KEYS?0xFFFF7A45:0xFFFF3EA5;
     k.setBackground(glass(pc[1],oc,10));
    }
    if(kind==5&&preset==DesignTools.NEON_OUTLINE){
     k.setTextColor(pc[5]);k.setPaintFlags(k.getPaintFlags()|android.graphics.Paint.UNDERLINE_TEXT_FLAG);}
    if(kind==4&&preset==DesignTools.NEON_OUTLINE)k.setTextColor(pc[4]);
    break;
   case DesignTools.SLEEK_GLASS: case DesignTools.STUDIO:
    if(kind==2&&preset==DesignTools.STUDIO){k.setBackground(fill(0xFFFFFFFF,20));k.setTextColor(0xFF4B2E9E);}
    else if(kind==2||kind==3||kind==5){
     GradientDrawable gd=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
      new int[]{0xFFFF5CA8,0xFF8B5CFF});gd.setCornerRadius(dp(kind==5?17:11));k.setBackground(gd);
     k.setTextColor(0xFFFFFFFF);
    }else if(kind>=4&&preset==DesignTools.SLEEK_GLASS)k.setBackground(glass(alpha(0xFFFFFFFF,22),0x44FFFFFF,17));
    else if(kind<4)k.setBackground(glass(pc[1],0x66C4B5F0,11));
    else if(kind==4)k.setTextColor(pc[4]);
    break;
   case DesignTools.CLEAN:
    if(kind==3){k.setBackground(fill(0xFF38BDF8,9));k.setTextColor(0xFF082F42);}
    else if(kind==6){k.setBackground(fill(0xFF16405C,17));k.setTextColor(0xFF7DD3FC);}
    else if(kind==7)k.setBackground(fill(pc[1],9));
    else if(kind<4)k.setBackground(fill(pc[1],9));
    else if(kind==5){k.setTextColor(0xFF38BDF8);k.setPaintFlags(k.getPaintFlags()|android.graphics.Paint.UNDERLINE_TEXT_FLAG);}
    else if(kind==4)k.setTextColor(pc[4]);
    break;
   case DesignTools.CUSTOM: {
    int shape=DesignTools.clampMakerShape(Prefs.i(this,"makerShape",DesignTools.MAKER_DEF_SHAPE));
    int glow=Math.max(0,Math.min(100,Prefs.i(this,"makerGlow",DesignTools.MAKER_DEF_GLOW)));
    if(kind>=4){k.setBackground(glass(pc[1],kind==5?pc[5]:0x33FFFFFF,17));}
    else if(shape==DesignTools.SHAPE_FLAT){if(kind==3)k.setTextColor(pc[5]);}
    else{
     int rad=shape==DesignTools.SHAPE_PILL?20:shape==DesignTools.SHAPE_SQUARE?3:radius;
     k.setBackground(glass(kind==3?pc[5]:pc[1],
      shape==DesignTools.SHAPE_SCULPTED||glow>40?pc[5]:0x33FFFFFF,rad));
     if(kind==3)k.setTextColor(onAccent(pc[5]));
    }
    break;
   }
   default:
    k.setBackground(glass(pc[1],0x22FFFFFF,11));
    break;
  }
  return k;
 }
 View previewKeyboard(int[] col){return previewKeyboard(col,-1);}
 View previewKeyboardClassic(int[] col){
  previewCol=col;
  // Parity with the real IME: panel = theme bg, toolbar icons sit on
  // the panel, pills are accent at 64/34 alpha, enter is accent text
  // on a 55-alpha accent wash, spacebar honors mode/color/opacity/size,
  // and one-hand/floating/bottom/layout all show up here.
  LinearLayout outer=new LinearLayout(this);outer.setOrientation(LinearLayout.VERTICAL);
  outer.setBackground(glass(col[0],0x22FFFFFF,18));
  outer.setPadding(dp(6),dp(6),dp(6),dp(6));
  LinearLayout kb=new LinearLayout(this);kb.setOrientation(LinearLayout.VERTICAL);
  int oh=Prefs.b(this,"patch_onehand",true)?Math.max(0,Math.min(2,Prefs.i(this,"oneHand",0))):0;
  int sidePad=0;
  // side insets are proportional; approximated with weights below
  LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(LinearLayout.HORIZONTAL);
  float leftW=oh==2?0.22f:0f,rightW=oh==1?0.22f:0f;
  if(Prefs.b(this,"patch_floating",false)){
   float fw=Math.max(60,Math.min(100,Prefs.i(this,"floatWidth",88)))/100f;
   float shrink=(1f-fw)/2f;leftW+=shrink;rightW+=shrink;
  }
  if(leftW>0){View sp=new View(this);sp.setLayoutParams(new LinearLayout.LayoutParams(0,1,leftW));wrap.addView(sp);}
  kb.setLayoutParams(new LinearLayout.LayoutParams(0,-2,Math.max(0.2f,1f-leftW-rightW)));
  wrap.addView(kb);
  if(rightW>0){View sp=new View(this);sp.setLayoutParams(new LinearLayout.LayoutParams(0,1,rightW));wrap.addView(sp);}
  outer.addView(wrap);
  float hScale=Math.max(62,Math.min(135,Prefs.i(this,"height",86)))/86f;
  float tScale=Math.max(75,Math.min(135,Prefs.i(this,"keyText",94)))/94f;
  int gapDp=Math.max(0,Math.min(12,Prefs.i(this,"gap",3)));
  int corner=Prefs.b(this,"patch_key_shape",true)?Math.max(0,Math.min(24,Prefs.i(this,"corner",10))):4;
  int keyH=Math.max(24,(int)(38*hScale));
  LinearLayout bar=new LinearLayout(this);bar.setOrientation(LinearLayout.HORIZONTAL);bar.setGravity(Gravity.CENTER_VERTICAL);
  boolean hubBar=Prefs.b(this,"patch_hub_toolbar",true)
   &&HubTools.toolbarMode(Prefs.sp(this).contains("toolbarStyle")
    ?Prefs.i(this,"toolbarStyle",0):null)!=HubTools.TOOLBAR_LEGACY;
  if(hubBar&&Prefs.i(this,"hubPosition",0)!=1){
   TextView hv=text("✦",16,col[5],true);hv.setGravity(Gravity.CENTER);
   LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(36),dp(34));
   hp.rightMargin=dp(4);hv.setLayoutParams(hp);bar.addView(hv);
  }else if(!hubBar){
  String[][] icons={{"☺","patch_emoji"},{"▭","patch_clip_toolbar"},{"◉","patch_voice"},{"✂","patch_snippets"},{"⚙","patch_backup"}};
  if(Prefs.b(this,"patch_toolbar_order",true)){
   int ord=Math.max(0,Math.min(2,Prefs.i(this,"toolbarOrder",0)));
   if(ord==1)icons=new String[][]{{"▭","patch_clip_toolbar"},{"☺","patch_emoji"},{"◉","patch_voice"},{"✂","patch_snippets"},{"⚙","patch_backup"}};
   else if(ord==2)icons=new String[][]{{"◉","patch_voice"},{"▭","patch_clip_toolbar"},{"☺","patch_emoji"},{"✂","patch_snippets"},{"⚙","patch_backup"}};
  }
  int tc=Prefs.b(this,"patch_toolbar_count",true)?Math.max(3,Math.min(7,Prefs.i(this,"toolbarCount",5))):5;
  int shown=0;
  for(String[] ic:icons){if(shown>=tc-1)break;
   boolean on=ic[1].equals("patch_clip_toolbar")
    ?(Prefs.b(this,"patch_clip_toolbar",true)&&Prefs.b(this,"patch_clip_enhance",true))
    :Prefs.b(this,ic[1],true);
   if(!on)continue;
   TextView iv=text(ic[0],14,col[3],false);iv.setGravity(Gravity.CENTER);
   LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(36),dp(34));ip.rightMargin=dp(4);iv.setLayoutParams(ip);bar.addView(iv);shown++;}
  }
  String[] allPills={"＋teh","✓ the","you","your","thanks"};
  int pillCount=SettingsCatalog.clampSuggCount(Prefs.i(this,"suggCount",3));
  String[] pills=java.util.Arrays.copyOf(allPills,pillCount);
  for(int i=0;i<pills.length;i++){
   TextView pv=text(pills[i],12,col[3],i==1);pv.setGravity(Gravity.CENTER);
   pv.setBackground(fill(0x00000000,16));
   pv.setPadding(dp(8),dp(6),dp(8),dp(6));
   LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(0,dp(34),1);pp.rightMargin=dp(4);pv.setLayoutParams(pp);bar.addView(pv);}
  if(hubBar&&Prefs.i(this,"hubPosition",0)==1){
   TextView hv=text("✦",16,col[5],true);hv.setGravity(Gravity.CENTER);
   hv.setLayoutParams(new LinearLayout.LayoutParams(dp(36),dp(34)));bar.addView(hv);
  }else if(!hubBar&&Prefs.b(this,"patch_toolbar_menu",true)){
   TextView mv=text("⋯",16,col[3],true);mv.setGravity(Gravity.CENTER);
   mv.setLayoutParams(new LinearLayout.LayoutParams(dp(36),dp(34)));bar.addView(mv);}
  TextView hide=text("⌄",16,col[3],false);hide.setGravity(Gravity.CENTER);
  hide.setLayoutParams(new LinearLayout.LayoutParams(dp(36),dp(34)));bar.addView(hide);
  kb.addView(bar);
  String[][] layouts={{"qwertyuiop","asdfghjkl","zxcvbnm"},
   {"qwertzuiop","asdfghjkl","yxcvbnm"},
   {"azertyuiop","qsdfghjklm","wxcvbn"},
   {"',.pyfgcrl","aoeuidhtns",";qjkxbmwvz"},
   {"qwfpgjluy;","arstdhneio","zxcvbkm"}};
  int li=Prefs.b(this,"patch_layouts",true)?Math.max(0,Math.min(4,Prefs.i(this,"layoutIdx",0))):0;
  java.util.List<String> rows=new ArrayList<>();
  if(Prefs.b(this,"numberRow",false))rows.add("1234567890");
  rows.add(layouts[li][0]);rows.add(layouts[li][1]);
  rows.add("⇧"+layouts[li][2]+"⌫");
  for(String row:rows){
   LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);
   LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(4+gapDp/2);r.setLayoutParams(rp);
   if(row.length()==9){View sp=new View(this);sp.setLayoutParams(new LinearLayout.LayoutParams(0,1,0.45f));r.addView(sp);}
   for(int i=0;i<row.length();i++){
    char ch=row.charAt(i);
    float wgt=(ch=='⇧'||ch=='⌫')?1.5f:1f;
    char disp=Prefs.b(this,"patch_upper_labels",false)&&Character.isLetter(ch)?Character.toUpperCase(ch):ch;
    TextView k=text(""+disp,(int)(13*tScale),col[3],false);k.setGravity(Gravity.CENTER);
    k.setBackground(glass((ch=='⇧'||ch=='⌫')&&Prefs.i(this,"mechAccentKeys",1)>=2?col[5]:col[1],AppearanceTools.luminance(col[1])>0.5?0x22000000:0x22FFFFFF,Math.max(4,corner)));if(Prefs.b(this,"patch_mech",true))k.setElevation(dp(3));
    LinearLayout.LayoutParams kp=new LinearLayout.LayoutParams(0,dp(keyH),wgt);
    kp.leftMargin=dp(1+gapDp/2);kp.rightMargin=dp(1+gapDp/2);k.setLayoutParams(kp);r.addView(k);}
   if(row.length()==9){View sp=new View(this);sp.setLayoutParams(new LinearLayout.LayoutParams(0,1,0.45f));r.addView(sp);}
   kb.addView(r);}
  LinearLayout br=new LinearLayout(this);br.setOrientation(LinearLayout.HORIZONTAL);
  LinearLayout.LayoutParams brp=new LinearLayout.LayoutParams(-1,-2);brp.topMargin=dp(4+gapDp/2);br.setLayoutParams(brp);
  TextView sym=text("?123",12,col[3],false);sym.setGravity(Gravity.CENTER);sym.setBackground(glass(col[1],0x22FFFFFF,Math.max(4,corner)));
  sym.setLayoutParams(new LinearLayout.LayoutParams(0,dp(keyH),1.6f));br.addView(sym);
  TextView comma=text(",",12,col[3],false);comma.setGravity(Gravity.CENTER);comma.setBackground(glass(col[1],0x22FFFFFF,Math.max(4,corner)));
  LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,dp(keyH),0.9f);cp.leftMargin=dp(4);comma.setLayoutParams(cp);br.addView(comma);
  String spLbl=Prefs.spaceLabel(this);
  int scm=Math.max(0,Math.min(3,Prefs.i(this,"spaceColorMode",0)));
  int spColor=scm==1?col[5]:scm==2?0xFFFFFFFF:scm==3?Prefs.i(this,"spaceColor",0xFFFF5CA8):col[4];
  TextView space=text(spLbl.isEmpty()?"":(Prefs.i(this,"spaceMode",0)==0&&Prefs.b(this,"patch_space_logo",true)?spLbl+" ●":spLbl),
   Math.max(8,(int)(12*tScale*Math.max(50,Math.min(200,Prefs.i(this,"spaceSize",100)))/100f)),spColor,false);
  space.setGravity(Gravity.CENTER);
  space.setAlpha(Math.max(10,Math.min(100,Prefs.i(this,"spaceOpacity",100)))/100f);
  space.setBackground(glass(col[1],0x22FFFFFF,Math.max(4,corner)));
  LinearLayout.LayoutParams spp=new LinearLayout.LayoutParams(0,dp(keyH),4.6f*Math.max(70,Math.min(140,Prefs.i(this,"spaceWidth",100)))/100f);spp.leftMargin=dp(4);spp.rightMargin=dp(4);space.setLayoutParams(spp);br.addView(space);
  TextView dot=text(".",12,col[3],false);dot.setGravity(Gravity.CENTER);dot.setBackground(glass(col[1],0x22FFFFFF,Math.max(4,corner)));
  dot.setLayoutParams(new LinearLayout.LayoutParams(0,dp(keyH),0.9f));br.addView(dot);
  TextView enter=text("⏎",14,col[5],true);enter.setGravity(Gravity.CENTER);
  enter.setBackground(fill(AppearanceTools.blendOver(col[5],col[1],55),Math.max(4,corner)));
  LinearLayout.LayoutParams enp=new LinearLayout.LayoutParams(0,dp(keyH),1.6f);enp.leftMargin=dp(4);enter.setLayoutParams(enp);br.addView(enter);
  kb.addView(br);
  NavTools.Snapshot navSnap=navSnapshot();
  int navDp=navReserveDp(navSnap);
  int bottomDp=Math.max(0,Prefs.i(this,"bottom",4))
   +(Prefs.b(this,"patch_floating",false)?Math.max(0,Prefs.i(this,"floatLift",24)):0)
   +navDp;
  if(bottomDp>0){View sp=new View(this);sp.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(Math.min(96,bottomDp))));kb.addView(sp);}
  outer.addView(text("live preview — "+Prefs.themeName(this)+"  •  height "+Prefs.i(this,"height",86)+"%  •  text "+Prefs.i(this,"keyText",94)+"%  •  gap "+gapDp+"dp  •  corners "+corner+"dp"
   +(oh==1?"  •  one-hand left":oh==2?"  •  one-hand right":"")
   +(Prefs.b(this,"patch_floating",false)?"  •  floating "+Prefs.i(this,"floatWidth",88)+"% +"+Prefs.i(this,"floatLift",24)+"dp":"")
   +"  •  nav "+NavTools.modeName(NavTools.effectiveMode(navSnap.detectedMode(),navOverridePref()))
   +" +"+navDp+"dp  •  bottom pad "+bottomDp+"dp",10,col[4],false));
  return outer;
 }
 Runnable previewRun;
 void refreshPreview(){
  if(previewHolder==null||previewCol==null)return;
  if(previewRun!=null)handler.removeCallbacks(previewRun);
  previewRun=()->{if(previewHolder!=null&&previewCol!=null){
   previewHolder.removeAllViews();previewHolder.addView(previewKeyboard(previewCol,previewForce));}};
  handler.postDelayed(previewRun,60);}
 String autofillStatus(){
  try{android.view.autofill.AutofillManager am=(android.view.autofill.AutofillManager)getSystemService("autofill");
   if(am==null)return "autofill: not on this phone apparently.";
   boolean has=android.os.Build.VERSION.SDK_INT>=27?am.hasEnabledAutofillServices():am.isEnabled();
   return has?"✓ autofill's on — login chips pop up above the keys."
             :"autofill's off — pick your manager below and chips will show.";
  }catch(Exception e){return "autofill, not sure: "+e.getMessage();}
 }
 int countOn(){int n=0;for(String[] p:SETTINGS)if(Prefs.b(this,p[2],p[3].equals("1")))n++;return n;}
 // ---------- Settings (correlating tabs, no endless scroll) ----------
 // v0.17.0: 8 tabs, each section in exactly one tab (SettingsCatalog),
 // one section open at a time, search across every tab, live preview
 // pinned at the top of the page. Ideas inspired by public Gboard /
 // SwiftKey / Samsung Keys Cafe / HeliBoard / FlorisBoard / FUTO
 // settings docs, original Sleek code.
 static final String[] SECTIONS={"Languages & layout","Preferences","Theme","Autocorrect","Typing aids","Glide typing","Prediction & dictionary","Voice typing","Clipboard","Emoji","Toolbar & hub","Editing & gestures","Advanced"};
 static final String[] SECTION_SUB={
  "layouts, globe key, numeric keypad, full row",
  "size, one hand, floating, vibration, sound, popup",
  "themes, spacebar presets, frosted, borders, animations",
  "autocorrect, shorthand, caps, punctuation, grammar",
  "calculator, snippets, symbols, hold numbers, flicks",
  "swipe through the letters, trail",
  "suggestions, next word, your words + saved emails",
  "mic, voice punctuation, compact toolbar",
  "clip history, pins, retention, quick paste",
  "emoji panel, favorites, categories, kaomoji",
  "hub button, toolbar buttons, quick actions",
  "cursor, swipe tricks, backspace speed, undo",
  "autofill, incognito, backup, root + dev tabs"};
 boolean settingsCategoryOpen=false;
 int settingsTab(){
  int byName=SettingsCatalog.tabForName(Prefs.sp(this).getString("settingsCategory",""));
  if(byName>=0)return byName;
  return SettingsCatalog.migrateTab(Prefs.i(this,"settingsTab",3));}
 void setSettingsTab(int cat){
  int c=SettingsCatalog.clampTab(cat);
  Prefs.sp(this).edit().putInt("settingsTab",c)
   .putString("settingsCategory",SettingsCatalog.TABS[c]).apply();}
 void openAnimStudio(){
  tab="Settings";settingsCategoryOpen=true;patchQuery="";
  setSettingsTab(SettingsCatalog.tabForSection("Theme"));
  openSections.clear();openSections.add("Theme");
  expandedPatch="patch_key_anim";scrollToTag="animStudio";build();}
 void openSetting(String section,String key){
  tab="Settings";settingsCategoryOpen=true;
  setSettingsTab(SettingsCatalog.tabForSection(section));
  openSections.clear();openSections.add(section);expandedPatch=key;build();}
 int categoryOn(int cat){int n=0;for(String[] p:SETTINGS)
  if(SettingsCatalog.tabForSection(p[0])==cat&&Prefs.b(this,p[2],p[3].equals("1")))n++;return n;}
 int categoryTotal(int cat){int n=0;for(String[] p:SETTINGS)
  if(SettingsCatalog.tabForSection(p[0])==cat)n++;return n;}
 // Clean categorized settings, Gboard-style structure adapted to
 // Sleek: category list -> category page -> sections. Search spans
 // every category. Every setting lives in exactly one category.
 void settings(int[] col){
  String q=patchQuery.trim().toLowerCase();
  int curTab=settingsTab();
  if(q.isEmpty()&&!settingsCategoryOpen){
   sectionHead("settings","pick a category","8 plain categories. every setting kept, nothing duplicated. search finds anything.",col);
  }else if(q.isEmpty()){
   root.addView(rowButton("‹","all categories",SettingsCatalog.TABS[curTab]+"  •  "+SettingsCatalog.TAB_SUB[curTab],col,
    v->{settingsCategoryOpen=false;expandedPatch="";build();}));
   sectionHead(SettingsCatalog.TABS[curTab],SettingsCatalog.TAB_SUB[curTab],null,col);
  }else{
   sectionHead("settings","search results","matches from every category. clear search to browse.",col);
  }
  previewHolder=null;
  if(q.isEmpty()&&(!settingsCategoryOpen||curTab==1)){
   LinearLayout pv=card(col);pv.setBackground(glass(col[2],alpha(col[5],90),24));
   pv.addView(eyebrow("live preview",col));
   previewHolder=new LinearLayout(this);previewHolder.setOrientation(LinearLayout.VERTICAL);
   previewHolder.addView(previewKeyboard(col));pv.addView(previewHolder);root.addView(pv);
  }
  EditText search=new EditText(this);search.setHint("search settings — try mic, colour, swipe, paste…");
  search.setHintTextColor(col[4]);search.setTextColor(col[3]);search.setTextSize(15);search.setSingleLine(true);
  search.setBackground(glass(col[1],alpha(col[5],80),18));search.setPadding(dp(16),dp(13),dp(16),dp(13));
  LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=dp(14);search.setLayoutParams(sp);
  building=true;search.setText(patchQuery);search.setSelection(patchQuery.length());building=false;
  search.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int a,int b,int c){}
   public void onTextChanged(CharSequence s,int a,int b,int c){}
   public void afterTextChanged(Editable s){
    if(building)return;patchQuery=s.toString();wantSearchFocus=true;
    if(searchRun!=null)handler.removeCallbacks(searchRun);
    searchRun=()->build();handler.postDelayed(searchRun,180);
   }});
  root.addView(search);
  if(wantSearchFocus){wantSearchFocus=false;search.post(()->{search.requestFocus();search.setSelection(search.getText().length());});}
  if(!q.isEmpty()){
   LinearLayout clearRow=new LinearLayout(this);clearRow.setOrientation(LinearLayout.HORIZONTAL);
   clearRow.addView(chip("✕ clear search",false,col,v->{patchQuery="";build();}));
   int hits=0;for(String[] p:SETTINGS)if(SettingsCatalog.matches(q,p[0],p[1],p[4]))hits++;
   clearRow.addView(text("  "+hits+" match"+(hits==1?"":"es"),12,col[4],false));
   root.addView(clearRow);
  }
  if(q.isEmpty()&&!settingsCategoryOpen){
   for(int cat=0;cat<SettingsCatalog.TABS.length;cat++){
    final int cc=cat;
    root.addView(rowButton(SettingsCatalog.TAB_ICONS[cat],
     SettingsCatalog.TABS[cat],
     SettingsCatalog.TAB_SUB[cat]+"  •  "+categoryOn(cat)+"/"+categoryTotal(cat)+" on",
     col,v->{
      setSettingsTab(cc);
      settingsCategoryOpen=true;expandedPatch="";
      openSections.clear();
      for(String sec:SECTIONS)if(SettingsCatalog.sectionInTab(sec,cc))openSections.add(sec);
      build();}));
   }
   LinearLayout fc=card(col);
   fc.addView(body(countOn()+" of "+SETTINGS.length+" settings on. no internet, no tracking, no promo junk — that part is not a toggle, it is just how sleekboard is built. google server stuff (ai writing, ocr, gif search) is not faked. category structure inspired by public gboard settings docs — original sleek code, nothing copied.",col));
   fc.addView(primary("turn everything on",col,v->{
    // Only default-on features: the old version also flipped
    // incognito + always-incognito on, which silently killed word
    // and email learning until it was found in Advanced.
    SharedPreferences.Editor e=Prefs.sp(this).edit();
    for(String[] p:SETTINGS)if(p[3].equals("1"))e.putBoolean(p[2],true);
    e.putBoolean("patch_incognito",false);
    e.putBoolean("patch_always_incognito",false);
    e.apply();toast("all on, go crazy");build();}));
   root.addView(fc);
   return;
  }
  int totalShown=0;
  for(int si=0;si<SECTIONS.length;si++){
   String sec=SECTIONS[si];
   if(q.isEmpty()&&!SettingsCatalog.sectionInTab(sec,curTab))continue;
   java.util.List<String[]> items=new ArrayList<>();
   for(String[] p:SETTINGS)if(p[0].equals(sec)
     &&SettingsCatalog.matches(q,p[0],p[1],p[4]))items.add(p);
   boolean extraMatch=!q.isEmpty()&&sectionExtraText(sec).contains(q);
   if(!q.isEmpty()&&items.isEmpty()&&!extraMatch)continue;
   totalShown+=items.size();
   root.addView(groupHeader(sec,SECTION_SUB[si],items,col,!q.isEmpty()));
   if(sec.equals("Clipboard"))root.addView(clipboardSharedCard(col));
   if(sec.equals("Toolbar & hub"))root.addView(toolbarCard(col));
   for(String[] p:items){
    root.addView(toggleCard(p[1],p[4],p[2],p[3].equals("1"),col));
    if(p[2].equals(expandedPatch))root.addView(settingDetail(p,col));
   }
   if(q.isEmpty()||extraMatch)sectionExtras(sec,col);
  }
  if(totalShown==0&&!q.isEmpty()){
   LinearLayout ec=card(col);ec.addView(h2("nothing matches",col));
   ec.addView(body("shorter search, or clear it and browse the categories.",col));
   ec.addView(primary("clear it",col,v->{patchQuery="";build();}));root.addView(ec);}
 }
 String sectionExtraText(String sec){
  if(sec.equals("Preferences"))return "size presets compact normal large one hand sliders height text gap bottom corners hold delay landscape width navigation gesture buttons bottom edge flush nav spacebar width sound volume vibration popup";
  if(sec.equals("Theme"))return "design preset type lab crystal caps arcade deck sleek glass neon outline mono minimal studio clean neon keys classic theme maker keycap shape background font spacing radius glow 3d press marquee wave grid animation preset dropdown color palette rainbow gradient sparkle glow speed intensity demo themes border width uppercase labels spacebar presets animated bear cat fox moon heartbeat equalizer";
  if(sec.equals("Prediction & dictionary"))return "dictionary your words emails saved emails export import forget blocked words";
  if(sec.equals("Typing aids"))return "snippets shortcuts calculator symbols";
  if(sec.equals("Autocorrect"))return "autocorrect strength correction shorthand punctuation";
  if(sec.equals("Clipboard"))return "clips history pins retention quick paste clear";
  if(sec.equals("Toolbar & hub"))return "hub toolbar icons order menu actions";
  if(sec.equals("Emoji"))return "emoji size kaomoji favorites";
  if(sec.equals("Voice typing"))return "voice mic dictation";
  if(sec.equals("Advanced"))return "backup export import bug report debug reset forget root tab dev tab show hide su diagnostics incognito autofill";
  if(sec.equals("Languages & layout"))return "layout qwertz azerty dvorak colemak globe language";
  if(sec.equals("Glide typing"))return "glide swipe trail";
  if(sec.equals("Editing & gestures"))return "cursor swipe backspace undo redo trackpad";
  return "";
 }
 View groupHeader(String sec,String sub,java.util.List<String[]> items,int[] col,boolean searching){
  LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.VERTICAL);
  r.setPadding(dp(4),dp(20),dp(4),dp(2));
  String where=searching?"  •  "+SettingsCatalog.TABS[SettingsCatalog.tabForSection(sec)]:"";
  r.addView(text(sec+where,13,col[5],true));
  r.addView(text(sub,11,col[4],false));
  return r;
 }
 View sectionHeader(String sec,String sub,java.util.List<String[]> items,int[] col,boolean open){
  LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setGravity(Gravity.CENTER_VERTICAL);
  r.setPadding(dp(16),dp(14),dp(14),dp(14));
  r.setBackground(glass(open?col[2]:col[1],open?alpha(col[5],110):0x22FFFFFF,24));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(14);r.setLayoutParams(lp);
  LinearLayout tx=new LinearLayout(this);tx.setOrientation(LinearLayout.VERTICAL);
  tx.addView(text(sec,16,col[3],true));tx.addView(text(sub,11,col[4],false));
  r.addView(tx,new LinearLayout.LayoutParams(0,-2,1));
  int on=0;for(String[] p:items)if(Prefs.b(this,p[2],p[3].equals("1")))on++;
  TextView cnt=text(" "+on+"/"+items.size()+" ",11,onAccent(col[5]),true);
  cnt.setBackground(fill(col[5],14));cnt.setPadding(dp(8),dp(3),dp(8),dp(3));r.addView(cnt);
  r.addView(text(open?"  ▾":"  ▸",18,col[5],true));
  r.setOnClickListener(v->{if(openSections.contains(sec))openSections.remove(sec);else openSections.add(sec);build();});
  return r;
 }
 // dropdown: tap to open the list right under it, tap a row to pick
 View dropdown(String id,String label,String[] options,int current,int[] col,java.util.function.IntConsumer pick){
  LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(LinearLayout.VERTICAL);
  wrap.setPadding(dp(6),dp(8),dp(6),dp(2));
  wrap.addView(text(label,14,col[3],true));
  boolean open=id.equals(openDropdown);
  LinearLayout head=new LinearLayout(this);head.setOrientation(LinearLayout.HORIZONTAL);head.setGravity(Gravity.CENTER_VERTICAL);
  head.setPadding(dp(14),dp(12),dp(14),dp(12));head.setBackground(glass(col[1],alpha(col[5],90),16));
  LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.topMargin=dp(6);head.setLayoutParams(hp);
  head.addView(text(options.length==0?"nothing to pick":options[Math.max(0,Math.min(options.length-1,current))],15,col[3],true),new LinearLayout.LayoutParams(0,-2,1));
  head.addView(text(open?"▾":"▸",18,col[5],true));
  head.setOnClickListener(v->{openDropdown=open?"":id;build();});
  wrap.addView(head);
  if(open){
   LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);
   list.setPadding(dp(6),dp(6),dp(6),dp(6));list.setBackground(glass(col[1],0x22FFFFFF,16));
   LinearLayout.LayoutParams llp=new LinearLayout.LayoutParams(-1,-2);llp.topMargin=dp(6);list.setLayoutParams(llp);
   for(int i=0;i<options.length;i++){final int ii=i;
    TextView row=text((ii==current?"● ":"○ ")+options[ii],14,ii==current?col[5]:col[3],ii==current);
    row.setPadding(dp(10),dp(10),dp(10),dp(10));
    if(ii==current)row.setBackground(fill(alpha(col[5],36),12));
    row.setOnClickListener(v->{openDropdown="";pick.accept(ii);});
    list.addView(row);}
   wrap.addView(list);
  }
  return wrap;
 }
 View segmented(String label,String[] options,int current,int[] col,java.util.function.IntConsumer pick){
  LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(LinearLayout.VERTICAL);
  wrap.setPadding(dp(6),dp(8),dp(6),dp(2));
  wrap.addView(text(label,14,col[3],true));
  LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
  LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(6);row.setLayoutParams(rp);
  for(int i=0;i<options.length;i++){final int ii=i;
   Button b=new Button(this);b.setText(options[i]);b.setAllCaps(false);b.setTextSize(12);
   b.setTypeface(Prefs.typeface(this,ii==current));
   b.setTextColor(ii==current?onAccent(col[5]):col[3]);
   b.setBackground(ii==current?fill(col[5],14):glass(col[1],0x22FFFFFF,14));
   LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(48),1);bp.leftMargin=dp(3);bp.rightMargin=dp(3);b.setLayoutParams(bp);
   b.setOnClickListener(v->pick.accept(ii));row.addView(b);}
  wrap.addView(row);return wrap;
 }
 // the ONE place shared clipboard settings are set. every clipboard
 // feature (history, pins, quick paste, plain paste, toolbar, labels,
 // retention) reads these same prefs, so the controls are not repeated
 // inside each feature's options.
 // Toolbar settings in ONE clean card at the top of the section:
 // style, hub side, icon count, order. Feature details below only
 // explain themselves; controls are not duplicated per toggle.
 View toolbarCard(int[] col){
  LinearLayout c=card(col);c.setBackground(glass(col[2],alpha(col[5],80),20));
  c.addView(eyebrow("toolbar",col));
  String[] styles={"gboard strip","one hub button","pinned buttons"};
  // HubTools modes: 0 hub, 1 legacy pinned, 2 gboard strip (default)
  int mode=HubTools.toolbarMode(Prefs.sp(this).contains("toolbarStyle")
   ?Prefs.i(this,"toolbarStyle",0):null);
  int cur=mode==2?0:mode==0?1:2;
  c.addView(segmented("style",styles,cur,col,ii->{
   int m=ii==0?2:ii==1?0:1;
   Prefs.sp(this).edit().putInt("toolbarStyle",m)
    .putBoolean("patch_hub_toolbar",true).apply();
   toast(styles[ii]+" toolbar");build();}));
  if(mode!=1){
   c.addView(segmented("hub button side",new String[]{"left","right"},
    Math.max(0,Math.min(1,Prefs.i(this,"hubPosition",0))),col,
    ii->{Prefs.sp(this).edit().putInt("hubPosition",ii).apply();build();}));
  }else{
   c.addView(miniSlider("toolbar icons","toolbarCount",3,7,"",5,col));
   String[] orders={"emoji first","clipboard first","mic first"};
   c.addView(dropdown("toolbarOrder","icon order",orders,
    Math.max(0,Math.min(2,Prefs.i(this,"toolbarOrder",0))),col,
    ii->{Prefs.sp(this).edit().putInt("toolbarOrder",ii).apply();build();}));
  }
  c.addView(body(mode==2?"clean strip: hub, suggestions, mic, hide. tap ✦ for clips, emoji, snippets and tools."
   :mode==0?"one ✦ button plus suggestions. hold ✦ for the full app."
   :"old-school pinned icon row with your count and order.",col));
  return c;
 }
 View clipboardSharedCard(int[] col){
  LinearLayout c=card(col);c.setBackground(glass(col[2],alpha(col[5],80),20));
  c.addView(eyebrow("shared clipboard settings",col));
  c.addView(h2("history, pins & retention",col));
  c.addView(body("set once here — every clipboard feature below uses these same values.",col));
  c.addView(miniSlider("history clips to keep","clipLimit",5,100,"",20,col));
  c.addView(miniSlider("pinned clips max","clipPinnedLimit",0,50,"",20,col));
  int ri=HubTools.retentionIndex(Prefs.i(this,"clipRetentionH",24));
  c.addView(dropdown("clipRetentionH","keep clips for",HubTools.RETENTION_NAMES,ri,col,
   ii->{Prefs.sp(this).edit().putInt("clipRetentionH",HubTools.RETENTION_HOURS[ii]).apply();
    toast("clips kept for "+HubTools.RETENTION_NAMES[ii]);build();}));
  c.addView(miniToggle("auto-delete expired clips","patch_clip_retention",true,col));
  c.addView(body("pins never expire and do not eat the history limit. clips a password manager marks sensitive are never stored or previewed, no toggle for that one. history never leaves your phone. full history, search, pin and delete live in the \u2726 hub > clips.",col));
  c.addView(primary("clear clipboard history (pins stay)",col,v->{
   java.util.Set<String> pins=new java.util.HashSet<>();
   String pr=Prefs.sp(this).getString("clipPinned","");
   if(pr!=null&&!pr.isEmpty())for(String x:pr.split("\u0001"))if(!x.isEmpty())pins.add(x);
   StringBuilder sb=new StringBuilder(),tb=new StringBuilder();
   String raw=Prefs.sp(this).getString("clipHistory","");
   String tr=Prefs.sp(this).getString("clipTimes","");
   String[] parts=(raw==null||raw.isEmpty())?new String[0]:raw.split("\u0001");
   String[] times=(tr==null||tr.isEmpty())?new String[0]:tr.split(",");
   for(int i=0;i<parts.length;i++)if(pins.contains(parts[i])){
    if(sb.length()>0){sb.append('\u0001');tb.append(',');}
    sb.append(parts[i]);tb.append(i<times.length?times[i]:"0");}
   Prefs.sp(this).edit().putString("clipHistory",sb.toString())
    .putString("clipTimes",tb.toString()).apply();
   toast("history cleared, pins stay");}));
  return c;
 }
 // extras that belong to a section but are not on/off settings
 void sectionExtras(String sec,int[] col){
  if(sec.equals("Preferences")){
   LinearLayout pc=card(col);pc.addView(eyebrow("size presets",col));
   LinearLayout prow=new LinearLayout(this);prow.setOrientation(LinearLayout.HORIZONTAL);
   LinearLayout.LayoutParams prp=new LinearLayout.LayoutParams(-1,-2);prp.topMargin=dp(10);prow.setLayoutParams(prp);
   prow.addView(presetBtn("compact","the default",col,v->preset(86,94,3,4)));
   prow.addView(presetBtn("normal","gboard-ish",col,v->preset(100,100,4,6)));
   prow.addView(presetBtn("large","big keys",col,v->preset(118,112,5,8)));
   pc.addView(prow);
   pc.addView(segmented("one hand",new String[]{"off","left","right"},
     Math.max(0,Math.min(2,Prefs.i(this,"oneHand",0))),col,
     ii->{Prefs.sp(this).edit().putInt("oneHand",ii).apply();build();}));
   root.addView(pc);
   LinearLayout nc=card(col);nc.addView(eyebrow("navigation mode / bottom edge",col));
   nc.addView(body("gesture nav: the panel goes flush to the bottom of the screen with just a small safe strip under the spacebar — no empty gap. button nav: exactly the button bar height is reserved so keys never sit under the buttons. your bottom offset and floating lift still add on top, untouched.",col));
   nc.addView(segmented("navigation mode",new String[]{"auto","gesture","buttons"},
     navOverridePref(),col,
     ii->{Prefs.sp(this).edit().putInt("navModeOverride",ii).apply();build();}));
   nc.addView(body(navReadout(),col));
   root.addView(nc);
   sliderInto("keyboard height","height",62,135,"%",86,col);
   sliderInto("key text size","keyText",75,135,"%",94,col);
   sliderInto("gap between keys","gap",0,12," dp",3,col);
   sliderInto("bottom offset","bottom",0,48," dp",4,col);
   sliderInto("corners / key shape","corner",0,24," dp",10,col);
   sliderInto("hold delay","longDelay",200,700," ms",300,col);
   sliderInto("landscape width","landWidth",60,100,"%",100,col);
   sliderInto("spacebar width","spaceWidth",70,140,"%",100,col);
   sliderInto("keyboard width","kbWidthPct",55,100,"%",100,col);
   LinearLayout rc2=card(col);rc2.addView(eyebrow("freeform drag resize",col));
   rc2.addView(body("in the keyboard: hub ✦ > tools > ↕ resize, then drag the top edge for height, side edges for width, or the corner handle to scale everything together like a widget. tap ✓ when it fits.",col));
   root.addView(rc2);
  }else if(sec.equals("Theme")){
   root.addView(rowButton("✦","design presets + theme maker","wearing "+Prefs.themeName(this)+" — full presets, diy maker, simple themes in the themes tab",col,v->{tab="Themes";build();}));
   mechStudio(col);
   sliderInto("glow","glow",0,100,"%",30,col);
   sliderInto("key border width","borderWidth",0,4," dp",1,col);
   animationStudio(col);
  }else if(sec.equals("Prediction & dictionary")){
   dictionaryCard(col);
  }else if(sec.equals("Typing aids")){
   snippetsCard(col);
  }else if(sec.equals("Clipboard")){
   // nothing here: clipboardSharedCard() at the top of the section
   // is the one place history/pins/retention are set
  }else if(sec.equals("Emoji")){
   sliderInto("emoji size","emojiSize",70,160,"%",100,col);
  }else if(sec.equals("Advanced")){
   backupCard(col);
   LinearLayout rc=card(col);rc.addView(eyebrow("root + dev tabs",col));
   rc.addView(body("both tabs start hidden. showing a tab does not ask for su and does not turn anything on — root extras still start off inside the root tab, dev diagnostics still start off inside the dev tab.",col));
   rc.addView(rootToggle("show root tab","home / settings / themes / root navigation","showRootTab",false,col,on->{
    if(!on&&tab.equals("Root"))tab="Home";build();}));
   if(Prefs.b(this,"showRootTab",false))rc.addView(primary("open root tab",col,v->{tab="Root";build();}));
   if(Prefs.b(this,"showDevTab",false))rc.addView(primary("open dev tab",col,v->{tab="Dev";build();}));
   root.addView(rc);
  }
 }
 void sliderInto(String label,String key,int min,int max,String unit,int def,int[] col){
  LinearLayout c=card(col);c.setPadding(dp(12),dp(6),dp(12),dp(6));
  c.addView(miniSlider(label,key,min,max,unit,def,col));root.addView(c);
 }

 // Mechanical studio: profiles, RGB, sounds, 22 color themes x
 // light/dark/AMOLED, 54 signature themes unlocked by typing.
 // Patterns researched from Brams' public listing; all palettes,
 // geometry and sounds are original Sleek code (MechTools).
 void mechStudio(int[] col){
  LinearLayout c=card(col);c.setBackground(glass(col[2],alpha(col[5],90),24));
  c.addView(eyebrow("mechanical studio",col));
  c.addView(h2("keys you can feel",col));
  int points=Prefs.i(this,"mechPoints",0);
  int total=Prefs.i(this,"mechKeysTotal",0);
  c.addView(body("classic preset studio: these caps, rgb + palettes wear in classic — tap a palette or one-tap preset and classic loads with it. your settings stay saved under any design preset. 3d caps sink into their base with side walls, shadow and matte grain. "
   +total+" keys typed • "+points+" sleek points • "
   +MechTools.unlockedCount(points)+"/"+MechTools.SIGNATURE_COUNT
   +" signature themes unlocked. typing earns points, points unlock themes.",col));
  c.addView(miniToggle("mechanical keycaps","patch_mech",true,col));
  int prof=MechTools.clampProfile(Prefs.i(this,"mechProfile",0));
  c.addView(dropdown("mechProfile","keycap profile (17)",MechTools.PROFILE_NAMES,prof,col,
   ii->{Prefs.sp(this).edit().putInt("mechProfile",ii).putBoolean("patch_mech",true).apply();
    toast(MechTools.PROFILE_NAMES[ii]+" caps");build();}));
  c.addView(miniSlider("cap depth","mechDepth",30,200,"%",100,col));
  c.addView(miniToggle("matte texture + dish shading","patch_mech_matte",true,col));
  c.addView(miniToggle("caps lock light","patch_caps_light",true,col));
  c.addView(miniToggle("animated key entrance","patch_mech_entrance",true,col));
  int acc=Math.max(0,Math.min(3,Prefs.i(this,"mechAccentKeys",1)));
  c.addView(dropdown("mechAccentKeys","accent keys",
   new String[]{"none","enter only","enter + shift + delete","all function + space"},acc,col,
   ii->{Prefs.sp(this).edit().putInt("mechAccentKeys",ii).apply();build();}));
  c.addView(miniToggle("rgb backlight","patch_rgb",true,col));
  c.addView(miniToggle("rgb smooth fade","patch_rgb_smooth_fade",true,col));
  int fx=Math.max(0,Math.min(MechTools.RGB_EFFECTS.length-1,Prefs.i(this,"rgbEffect",0)));
  c.addView(dropdown("rgbEffect","rgb effect (12)",MechTools.RGB_EFFECTS,fx,col,
   ii->{Prefs.sp(this).edit().putInt("rgbEffect",ii).putBoolean("patch_rgb",true).apply();
    toast(MechTools.RGB_EFFECTS[ii]+" rgb");build();}));
  c.addView(miniSlider("backlight intensity","rgbIntensity",0,100,"%",35,col));
  c.addView(body("backlight color (24):",col));
  int rgbCur=Math.max(0,Math.min(MechTools.RGB_COLORS.length-1,Prefs.i(this,"rgbColor",1)));
  for(int r0=0;r0<MechTools.RGB_COLORS.length;r0+=8){
   LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
   LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,dp(40));rp.topMargin=dp(6);row.setLayoutParams(rp);
   for(int i=r0;i<Math.min(r0+8,MechTools.RGB_COLORS.length);i++){final int ii=i;
    Button b=new Button(this);b.setText(ii==rgbCur?"●":"");
    b.setTextColor(0xFF000000);b.setTextSize(14);
    b.setBackground(fill(MechTools.RGB_COLORS[ii],12));
    LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-1,1);
    bp.leftMargin=dp(3);bp.rightMargin=dp(3);b.setLayoutParams(bp);
    b.setOnClickListener(v->{Prefs.sp(this).edit().putInt("rgbColor",ii)
     .putBoolean("patch_rgb",true).apply();build();});
    row.addView(b);}
   c.addView(row);}
  int snd=MechTools.clampSound(Prefs.i(this,"mechSound",0));
  c.addView(dropdown("mechSound","mechanical sound (14)",MechTools.SOUND_NAMES,snd,col,
   ii->{Prefs.sp(this).edit().putInt("mechSound",ii).putBoolean("patch_sound",true).apply();
    toast(MechTools.SOUND_NAMES[ii]+" sound on");build();}));
  c.addView(miniSlider("click volume","soundVolume",0,100,"%",50,col));
  int mode=Math.max(0,Math.min(2,Prefs.i(this,"mechMode",0)));
  c.addView(segmented("theme mode",MechTools.MODE_NAMES,mode,col,
   ii->{Prefs.sp(this).edit().putInt("mechMode",ii).apply();build();}));
  int pal=Prefs.i(this,"mechPalette",-1);
  c.addView(body(pal<0?"wearing your sleek theme. tap a color theme to switch — every one comes in dark, light and amoled:"
   :"tap another, or go back to your sleek theme. mode above applies to all of them:",col));
  if(pal>=0)c.addView(primary("back to my sleek theme",col,v->{
   Prefs.sp(this).edit().putInt("mechPalette",-1).putInt("designPreset",DesignTools.CLASSIC).apply();Prefs.invalidateColors();build();}));
  for(int r0=0;r0<MechTools.THEME_NAMES.length;r0+=2){
   LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
   LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(6);row.setLayoutParams(rp);
   for(int i=r0;i<Math.min(r0+2,MechTools.THEME_NAMES.length);i++){final int ii=i;
    int[] tp=MechTools.themePalette(ii,mode);
    Button b=new Button(this);
    b.setText((pal==ii?"● ":"")+MechTools.THEME_NAMES[ii]);
    b.setAllCaps(false);b.setTextSize(12);
    b.setTypeface(Prefs.typeface(this,pal==ii));
    b.setTextColor(AppearanceTools.readableLabel(tp[1],tp[3]));
    b.setBackground(glass(tp[1],tp[5],16));
    LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(52),1);
    bp.leftMargin=dp(3);bp.rightMargin=dp(3);b.setLayoutParams(bp);
    b.setOnClickListener(v->{Prefs.sp(this).edit().putInt("mechPalette",ii)
     .putInt("designPreset",DesignTools.CLASSIC)
     .putBoolean("patch_mech",true).apply();Prefs.invalidateColors();
     toast(MechTools.THEME_NAMES[ii]+" loaded");build();});
    row.addView(b);}
   c.addView(row);}
  c.addView(body("one-tap presets — theme + caps + rgb + sound in one tap:",col));
  for(int r0=0;r0<MechTools.PRESET_NAMES.length;r0+=2){
   LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
   LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(6);row.setLayoutParams(rp);
   for(int i=r0;i<Math.min(r0+2,MechTools.PRESET_NAMES.length);i++){final int ii=i;
    int[] pr=MechTools.preset(ii);
    int[] tp=MechTools.themePalette(pr[0],pr[1]);
    Button b=new Button(this);
    b.setText(MechTools.PRESET_NAMES[ii]);
    b.setAllCaps(false);b.setTextSize(12);
    b.setTypeface(Prefs.typeface(this,false));
    b.setTextColor(AppearanceTools.readableLabel(tp[1],tp[3]));
    b.setBackground(glass(tp[1],tp[5],16));
    LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(52),1);
    bp.leftMargin=dp(3);bp.rightMargin=dp(3);b.setLayoutParams(bp);
    b.setOnClickListener(v->{int[] q=MechTools.preset(ii);
     Prefs.sp(this).edit().putInt("mechPalette",q[0])
      .putInt("mechMode",q[1]).putInt("mechProfile",q[2])
      .putInt("rgbEffect",q[3]).putInt("rgbColor",q[4])
      .putInt("mechSound",q[5]).putInt("mechAccentKeys",q[6])
      .putInt("mechDepth",q[7])
      .putBoolean("patch_mech",true).putBoolean("patch_rgb",true)
      .putBoolean("patch_rgb_smooth_fade",true)
      .putBoolean("patch_sound",true)
      .putInt("designPreset",DesignTools.CLASSIC).apply();Prefs.invalidateColors();
     toast(MechTools.PRESET_NAMES[ii]+" preset loaded");build();});
    row.addView(b);}
   c.addView(row);}
  c.addView(body("signature themes — unlock by typing ("+points+" pts):",col));
  for(int r0=0;r0<MechTools.SIGNATURE_COUNT;r0+=2){
   LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
   LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(6);row.setLayoutParams(rp);
   for(int i=r0;i<Math.min(r0+2,MechTools.SIGNATURE_COUNT);i++){final int ii=i;
    boolean un=MechTools.signatureUnlocked(ii,points);
    int[] tp=MechTools.signaturePalette(ii,mode);
    Button b=new Button(this);
    b.setText(un?(pal==100+ii?"● ":"")+MechTools.signatureName(ii)
     :"🔒 "+MechTools.signatureName(ii)+" • "+MechTools.signatureCost(ii));
    b.setAllCaps(false);b.setTextSize(11);
    b.setTypeface(Prefs.typeface(this,pal==100+ii));
    b.setTextColor(un?AppearanceTools.readableLabel(tp[1],tp[3]):col[4]);
    b.setBackground(glass(un?tp[1]:col[1],un?tp[5]:0x33FFFFFF,16));
    LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(52),1);
    bp.leftMargin=dp(3);bp.rightMargin=dp(3);b.setLayoutParams(bp);
    b.setOnClickListener(v->{
     if(!MechTools.signatureUnlocked(ii,Prefs.i(this,"mechPoints",0))){
      toast(MechTools.signatureName(ii)+" unlocks at "
       +MechTools.signatureCost(ii)+" pts — keep typing");return;}
     Prefs.sp(this).edit().putInt("mechPalette",100+ii)
      .putInt("designPreset",DesignTools.CLASSIC)
      .putBoolean("patch_mech",true).apply();Prefs.invalidateColors();
     toast(MechTools.signatureName(ii)+" loaded");build();});
    row.addView(b);}
   c.addView(row);}
  root.addView(c);
 }
 void animationStudio(int[] col){
  LinearLayout dc=card(col);dc.setBackground(glass(col[2],alpha(col[5],90),24));
  animStudioCard=dc;
  dc.addView(eyebrow("key press animation studio",col));
  AnimDemoView demo=new AnimDemoView(col);
  demo.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(130)));
  dc.addView(demo);
  int curA=Math.max(0,Math.min(ANIM_NAMES.length-1,Prefs.i(this,"animStyle",0)));
  dc.addView(dropdown("animStyle","animation preset",ANIM_NAMES,curA,col,ii->{
   Prefs.sp(this).edit().putInt("animStyle",ii).putBoolean("patch_key_anim",ii!=12).apply();
   toast(ANIM_NAMES[ii]+" animation on");build();}));
  dc.addView(body(ANIM_DESC[curA],col));
  if(curA==12)dc.addView(body("preset is Off, so the Key Press Animations toggle above stays off too — pick any other preset to turn animations back on.",col));
  int cm=Math.max(0,Math.min(3,Prefs.i(this,"animColorMode",0)));
  dc.addView(dropdown("animColorMode","animation color",
   new String[]{"theme accent","my custom color","rainbow (hue rolls)","color palette"},cm,col,ii->{
   Prefs.sp(this).edit().putInt("animColorMode",ii).apply();build();}));
  if(cm==1){
   dc.addView(body("tap your animation color:",col));
   dc.addView(colorPaletteRow("animColor",0xFFA78BFA,col));
  }else if(cm==3){
   int pal=Math.max(0,Math.min(Prefs.ANIM_PALETTE_NAMES.length-1,Prefs.i(this,"animPalette",0)));
   dc.addView(dropdown("animPalette","palette",Prefs.ANIM_PALETTE_NAMES,pal,col,ii->{
    Prefs.sp(this).edit().putInt("animPalette",ii).apply();build();}));
   dc.addView(paletteStrip(pal,col));
   dc.addView(body("each press walks to the next palette color, and color effects blend across the key.",col));
  }else if(cm==2){
   dc.addView(body("hue rolls by time and where the key sits, so the color is never the same twice.",col));
  }
  dc.addView(miniSlider("animation speed","animSpeed",25,300,"%",200,col));
  dc.addView(miniSlider("animation intensity","animIntensity",0,200,"%",100,col));
  dc.addView(miniSlider("animation glow","animGlow",0,200,"%",100,col));
  dc.addView(miniToggle("animate toolbar and prediction pills too","patch_anim_toolbar",true,col));
  dc.addView(miniToggle("release settle (keys ease back)","patch_anim_release",true,col));
  root.addView(dc);
 }
 View colorPaletteRow(String key,int def,int[] col){
  int[] palette={0xFFA78BFA,0xFFFF5CA8,0xFF38BDF8,0xFF4ADE80,0xFFFFB300,0xFFFF6B6B,0xFF00E5CC,0xFFFFFFFF};
  int cur=Prefs.i(this,key,def);
  LinearLayout pr=new LinearLayout(this);pr.setOrientation(LinearLayout.HORIZONTAL);
  LinearLayout.LayoutParams prp=new LinearLayout.LayoutParams(-1,-2);prp.topMargin=dp(8);pr.setLayoutParams(prp);
  for(int c0:palette){final int cc=c0;
   Button b=new Button(this);b.setText(cur==cc?"●":"○");b.setTextColor(cc);b.setTextSize(20);
   b.setBackground(glass(col[1],cur==cc?cc:0x33FFFFFF,16));
   LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(48),1);bp.leftMargin=dp(3);bp.rightMargin=dp(3);b.setLayoutParams(bp);
   b.setOnClickListener(v->{Prefs.sp(this).edit().putInt(key,cc).apply();build();});pr.addView(b);}
  return pr;
 }
 View paletteStrip(int pal,int[] col){
  LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
  LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,dp(18));rp.topMargin=dp(8);row.setLayoutParams(rp);
  for(int c0:Prefs.ANIM_PALETTES[pal]){
   View v=new View(this);v.setBackground(fill(c0,6));
   LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(0,-1,1);vp.leftMargin=dp(2);vp.rightMargin=dp(2);v.setLayoutParams(vp);row.addView(v);}
  return row;
 }
 static final String[] ANIM_NAMES={"Phantom Pop","Ripple","Glow Bloom","Squish","Lift","Bounce","Slide","Fade","Grow","Rainbow Wave","Neon Pulse","Minimal","Off","Color Splash","Gradient Wash","Per-Key Hue","Palette Cycle","Underglow Bloom","Sparkle Burst","3D Press","3D Neon Depth","3D Jelly","3D Prism"};
 static final String[] ANIM_DESC={
  "scale up with a violet glow ring","ring spreads out from the middle","halo blooms around the key",
  "presses down flat, wider and shorter","key rises up","springy overshoot scale","slides up",
  "fill fades in","big slow scale","hue rolls across by position","accent flash","just the highlight",
  "no animation at all","whole key floods with your animation color, letter stays crisp",
  "two palette colors wash across the key as a gradient","every key gets its own hue from where it sits",
  "each press steps to the next palette color","color blooms under the key and tints the keycap, two layers",
  "little sparkles burst off the key, colorized",
  "colored 3d keycap sinks into its base, side walls and shadow",
  "3d depth with a neon edge light under the cap",
  "3d jelly squash and wobble, colored sides",
  "cap lifts off a colored prism base"};
 // ---------- one setting's own options ----------
 // only controls for that exact setting live here. no siblings, no
 // whatever happened to be under it in the list.
 View settingDetail(String[] p,int[] col){
  LinearLayout c=card(col);c.setBackground(glass(col[2],alpha(col[5],80),20));
  LinearLayout head=new LinearLayout(this);head.setOrientation(LinearLayout.HORIZONTAL);head.setGravity(Gravity.CENTER_VERTICAL);
  LinearLayout tx=new LinearLayout(this);tx.setOrientation(LinearLayout.VERTICAL);
  tx.addView(eyebrow(p[0],col));tx.addView(h2(p[1],col));
  head.addView(tx,new LinearLayout.LayoutParams(0,-2,1));
  Button close=new Button(this);close.setText("✕ close");close.setAllCaps(false);close.setTextSize(12);
  close.setTextColor(col[5]);close.setBackground(glass(col[1],alpha(col[5],70),14));
  close.setPadding(dp(10),dp(6),dp(10),dp(6));
  close.setOnClickListener(v->{expandedPatch="";build();});head.addView(close);
  c.addView(head);
  c.addView(body(p[4],col));
  String k=p[2];
  switch(k){
   case "patch_autocorrect": {
    int st=Math.max(0,Math.min(2,Prefs.i(this,"autocorrectStrength",1)));
    c.addView(segmented("how hard it fixes",new String[]{"gentle","normal","aggressive"},st,col,
     ii->{Prefs.sp(this).edit().putInt("autocorrectStrength",ii).apply();build();}));
    c.addView(body("gentle only fixes when it is sure. aggressive fixes more, and guesses wrong more. two close guesses always go in the top bar instead of picking for you.",col));
    c.addView(miniToggle("correct words when i press space","patch_correct_on_space",true,col));
    c.addView(body("off = pressing space never replaces the word you typed (shorthand too). period, comma and friends still fix, and the top bar still offers the fix to tap.",col));
    c.addView(miniToggle("auto-protect words i spell out","patch_auto_protect",true,col));
    c.addView(body("backspace and retype letters inside a word, undo a fix and space it again, or type a name with a capital mid-sentence: that word is kept exactly as typed and added to your dictionary, like gboard learning it. hold any top-bar word to remove it again.",col));
    c.addView(miniToggle("backspace right after a fix undoes it","patch_autocorrect_undo",true,col));
    c.addView(miniToggle("learn my words (type it twice, it sticks)","patch_learn_words",true,col));
    c.addView(body("never runs in passwords, emails, urls or number fields. your dictionary words are never corrected.",col));
    c.addView(primary("your words, below in prediction & dictionary",col,v->openSetting("Prediction & dictionary","")));
    break; }
   case "patch_prediction": {
    c.addView(miniToggle("suggestions in the top bar","suggestions",true,col));
    c.addView(miniToggle("emoji prediction (fire → 🔥)","patch_emoji_predict",true,col));
    c.addView(body("learns your word pairs on your phone only, never in password or no-learning fields.",col));
    c.addView(primary("forget learned word pairs",col,v->{Prefs.sp(this).edit().remove("bigrams").apply();toast("pairs forgotten");}));
    break; }
   case "suggestions": {
    c.addView(miniSlider("suggestion pills up top","suggCount",1,5,"",3,col));
    c.addView(miniToggle("next-word prediction after space","patch_prediction",true,col));
    c.addView(miniToggle("your typed word sits in the top bar","patch_typed_word",true,col));
    c.addView(miniToggle("per-app off switch in the ⋯ menu","patch_per_app",true,col));
    break; }
   case "patch_expand":
    c.addView(body("ur becomes your or you're by the word before it, the other one sits in the top bar to tap. rn, pls, bc, idk, btw, tbh, omw and friends spell all the way out. gonna and wanna stay as typed, with going to and want to offered up top.",col));break;
   case "patch_typed_word":
    c.addView(body("tap ＋word in the top bar to add it to your dictionary and keep it exactly as typed. hold any top-bar word to add or remove it.",col));
    c.addView(primary("manage your words",col,v->openSetting("Prediction & dictionary","")));break;
   case "patch_correct_on_space":
    c.addView(body("on: space applies the fix (teh + space = the). off: space only spaces, your word stays yours. punctuation still corrects either way, and fixes still show in the top bar to tap.",col));break;
   case "patch_auto_protect":
    c.addView(body("words you spell out on purpose get protected automatically: edit letters inside the word, undo a correction and re-space it, or capitalize a name mid-sentence. protected words land in your dictionary with a star, never corrected or expanded. hold a top-bar word or tap it in your dictionary to un-protect it.",col));break;
   case "patch_learn_words":
    c.addView(body("learned words get suggested first and are never autocorrected. all of it stays on your phone.",col));
    c.addView(primary("see or forget your words",col,v->openSetting("Prediction & dictionary","")));break;
   case "patch_per_app":
    c.addView(body("in the app you want quiet, open the ⋯ menu on the keyboard and tap the no-suggestions button. same button turns them back on there.",col));break;
   case "patch_clip_toolbar": case "patch_clip_enhance": case "patch_clip_long":
   case "patch_clip_pin": case "patch_clip_labels": case "patch_clip_retention":
   case "patch_quick_paste": case "patch_paste_plain": {
    // only this feature's own explanation here. the shared controls
    // (history limit, pinned max, retention, clear) live once in
    // clipboardSharedCard() at the top of the Clipboard section --
    // they used to be repeated verbatim in every one of these.
    if(k.equals("patch_clip_enhance"))c.addView(body("clip history lives on your phone only. full history, search, pin and delete are in the \u2726 hub > clips.",col));
    else if(k.equals("patch_clip_long"))c.addView(body("lets history hold more clips before the oldest ones fall off.",col));
    else if(k.equals("patch_clip_pin"))c.addView(body("pinned clips stay at the top of hub > clips and never expire.",col));
    else if(k.equals("patch_clip_labels"))c.addView(body("clips in hub > clips get numbers and preview labels, easier to eyeball.",col));
    else if(k.equals("patch_clip_retention"))c.addView(body("expired clips get pruned automatically. pins never expire.",col));
    else if(k.equals("patch_clip_toolbar"))c.addView(body("keeps a clipboard button on the pinned toolbar for history and pins. in one-button hub mode, clips live in the \u2726 hub instead.",col));
    else if(k.equals("patch_quick_paste"))c.addView(body("the chip stays in the top bar for 10 minutes. tap pastes, hold dismisses. clips a password manager marks sensitive are never shown or stored.",col));
    else if(k.equals("patch_paste_plain"))c.addView(body("only the plain text gets pasted \u2014 fonts, colors and other formatting stay behind.",col));
    c.addView(body("history, pins and retention are shared settings, set once in the card at the top of this section.",col));
    break; }
   case "patch_hub_toolbar":
    c.addView(body("style and hub side live in the toolbar card at the top of this section. tap ✦ for clips, emoji, snippets, tools and quick settings; hold ✦ for the full sleekboard app.",col));break;
   case "patch_toolbar_count":
    c.addView(body("pinned toolbar mode only; the count slider is in the toolbar card at the top of this section. off = stock five.",col));break;
   case "patch_toolbar_order":
    c.addView(body("pinned toolbar mode only; icon order is in the toolbar card at the top of this section.",col));break;
   case "patch_toolbar_menu":
    c.addView(body("pinned toolbar mode only: the ⋯ button opens select, copy, cut, paste, cursor, forward delete, undo, case tools, number pad, kaomoji and settings. in hub mode all of that lives in ✦ tools.",col));break;
   case "patch_second_toolbar":
    c.addView(miniToggle("editing buttons on that row","patch_toolbar_edit",true,col));break;
   case "patch_frosted":
    c.addView(miniSlider("frosted see-through (opacity)","transparency",30,100,"%",70,col));
    c.addView(body("lower is more see-through. it is alpha, not real blur, so it stays fast.",col));break;
   case "patch_monet": {
    int[] mp=Prefs.monetPalette(this);
    if(mp==null)c.addView(body("no wallpaper colors readable on this rom yet — set a wallpaper, then reopen. system dynamic colors are the fallback.",col));
    else{
     c.addView(body("live from your wallpaper right now — change wallpaper and these change with it:",col));
     LinearLayout swr=new LinearLayout(this);swr.setOrientation(LinearLayout.HORIZONTAL);
     LinearLayout.LayoutParams swp=new LinearLayout.LayoutParams(-1,dp(34));swp.topMargin=dp(8);swr.setLayoutParams(swp);
     for(int mc:mp){View v=new View(this);v.setBackground(fill(mc,10));
      LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(0,-1,1);
      vp.leftMargin=dp(3);vp.rightMargin=dp(3);v.setLayoutParams(vp);swr.addView(v);}
     c.addView(swr);
     c.addView(body("accent "+hexColor(mp[5])+"  •  keys "+hexColor(mp[1])+"  •  panel "+hexColor(mp[0])
      +(Prefs.b(this,"patch_custom_accent",false)?"\nheads up: your custom accent is on, so it overrides the monet accent (keys/panel still follow the wallpaper).":""),col));
    }
    c.addView(primary("re-read wallpaper colors",col,v->{Prefs.invalidateColors();build();}));
    break; }
   case "patch_mech": case "patch_rgb": case "patch_rgb_smooth_fade":
   case "patch_caps_light":
   case "patch_mech_entrance":
    c.addView(body("the whole mechanical studio — profiles, rgb, sounds, color + signature themes — is one card in this section, right under themes.",col));break;
   case "patch_sound": {
    int snd=MechTools.clampSound(Prefs.i(this,"mechSound",0));
    c.addView(dropdown("mechSound","mechanical sound",MechTools.SOUND_NAMES,snd,col,
     ii->{Prefs.sp(this).edit().putInt("mechSound",ii).putBoolean("patch_sound",true).apply();toast(MechTools.SOUND_NAMES[ii]);build();}));
    c.addView(miniSlider("click volume","soundVolume",0,100,"%",50,col));
    c.addView(body("14 synthesized switch sounds, no recordings. space thocks lower, enter is brighter, delete is duller — each has its own voice.",col));
    break; }
   case "patch_amoled":
    c.addView(body("forces the keyboard background to true black on any theme. keys keep their theme color.",col));break;
   case "patch_rounded_panel": case "patch_key_shape":
    c.addView(miniSlider("corners / key shape","corner",0,24," dp",10,col));
    if(k.equals("patch_key_shape"))c.addView(body("off means nearly square keys, whatever the slider says.",col));
    break;
   case "patch_space_logo": {
    String[] modes={"sleekboard text + pink dot","icon only","icon + sleekboard text","my custom text","blank, no text at all","animated preset (15 to pick)"};
    int sm=Math.max(0,Math.min(5,Prefs.i(this,"spaceMode",0)));
    c.addView(dropdown("spaceMode","what the spacebar shows",modes,sm,col,
     ii->{Prefs.sp(this).edit().putInt("spaceMode",ii).putBoolean("patch_space_logo",true).apply();build();}));
    if(sm==1||sm==2){
     c.addView(body("tap your icon:",col));
     int curIcon=Math.max(0,Math.min(Prefs.SPACE_ICONS.length-1,Prefs.i(this,"spaceIcon",1)));
     for(int r0=0;r0<Prefs.SPACE_ICONS.length;r0+=8){
      LinearLayout ir=new LinearLayout(this);ir.setOrientation(LinearLayout.HORIZONTAL);
      LinearLayout.LayoutParams irp=new LinearLayout.LayoutParams(-1,-2);irp.topMargin=dp(6);ir.setLayoutParams(irp);
      for(int j=r0;j<Math.min(r0+8,Prefs.SPACE_ICONS.length);j++){final int jj=j;
       Button b=new Button(this);b.setText(Prefs.SPACE_ICONS[j]);b.setTextSize(17);
       b.setTextColor(jj==curIcon?onAccent(col[5]):col[3]);
       b.setBackground(jj==curIcon?fill(col[5],14):glass(col[1],0x22FFFFFF,14));
       LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(46),1);bp.leftMargin=dp(3);bp.rightMargin=dp(3);b.setLayoutParams(bp);
       b.setOnClickListener(v->{Prefs.sp(this).edit().putInt("spaceIcon",jj).apply();build();});ir.addView(b);}
      c.addView(ir);}
    }
    if(sm==3){
     EditText st=new EditText(this);st.setText(Prefs.sp(this).getString("spaceText","cali"));
     st.setHint("your spacebar text");st.setHintTextColor(col[4]);st.setTextColor(col[3]);st.setTextSize(15);
     st.setSingleLine(true);st.setBackground(glass(col[1],0x22FFFFFF,16));st.setPadding(dp(14),dp(12),dp(14),dp(12));
     c.addView(st);
     c.addView(primary("put it on the spacebar",col,v->{
      String t=st.getText().toString().trim();
      if(t.isEmpty()){toast("type something, or pick blank mode");return;}
      if(t.length()>24)t=t.substring(0,24);
      Prefs.sp(this).edit().putString("spaceText",t).apply();toast("spacebar says "+t);build();}));
    }

    if(sm==5){
     c.addView(body("tap a preset — previews animate like the real spacebar. your old label setting is kept if you switch back.",col));
     int curPreset=AppearanceTools.clampSpacePreset(Prefs.i(this,"spacePreset",0));
     for(int r0=0;r0<AppearanceTools.SPACE_PRESET_NAMES.length;r0+=3){
      LinearLayout ir=new LinearLayout(this);ir.setOrientation(LinearLayout.HORIZONTAL);
      LinearLayout.LayoutParams irp=new LinearLayout.LayoutParams(-1,-2);irp.topMargin=dp(8);ir.setLayoutParams(irp);
      for(int j=r0;j<Math.min(r0+3,AppearanceTools.SPACE_PRESET_NAMES.length);j++){
       final int jj=j;
       LinearLayout cell=new LinearLayout(this);cell.setOrientation(LinearLayout.VERTICAL);
       LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);
       cp.leftMargin=dp(3);cp.rightMargin=dp(3);cell.setLayoutParams(cp);
       SpacePresetView pv=new SpacePresetView(col,jj,jj==curPreset);
       pv.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(44)));
       cell.addView(pv);
       TextView nm=text(AppearanceTools.SPACE_PRESET_NAMES[jj],10,
        jj==curPreset?col[5]:col[4],jj==curPreset);
       nm.setGravity(Gravity.CENTER);cell.addView(nm);
       cell.setOnClickListener(v->{Prefs.sp(this).edit()
        .putInt("spacePreset",jj).putInt("spaceMode",5)
        .putBoolean("patch_space_logo",true).apply();
        toast("spacebar: "+AppearanceTools.SPACE_PRESET_NAMES[jj]);build();});
       ir.addView(cell);}
      c.addView(ir);}
     c.addView(miniToggle("animate the preset","patch_space_anim",true,col));
     c.addView(body("off = static first frame. animation pauses when the keyboard is hidden and only repaints the spacebar.",col));
    }
    if(sm!=4){
     c.addView(miniSlider("spacebar text/icon size","spaceSize",50,200,"%",100,col));
     c.addView(miniSlider("spacebar text/icon opacity","spaceOpacity",10,100,"%",100,col));
     String[] cmodes={"muted (theme)","accent","white","my color"};
     int scm=Math.max(0,Math.min(3,Prefs.i(this,"spaceColorMode",0)));
     c.addView(dropdown("spaceColorMode","spacebar color",cmodes,scm,col,
      ii->{Prefs.sp(this).edit().putInt("spaceColorMode",ii).apply();build();}));
     if(scm==3)c.addView(colorPaletteRow("spaceColor",0xFFFF5CA8,col));
    }
    c.addView(body("the live preview at the top of settings shows it. swipe, cursor and long-press on space work the same in every mode. turning this setting off blanks the spacebar.",col));
    break; }
   case "patch_custom_accent":
    c.addView(body("your accent rides on any theme, including monet. tap a color:",col));
    c.addView(colorPaletteRow("customAccent",0xFFA78BFA,col));
    c.addView(primary("back to theme accent",col,v->{Prefs.sp(this).edit().putBoolean("patch_custom_accent",false).apply();build();}));
    c.addView(primary("all themes",col,v->{tab="Themes";build();}));break;
   case "patch_key_anim": case "patch_anim_toolbar": case "patch_anim_release":
    c.addView(body("preset, color mode, palette, speed, intensity and glow are in the animation studio right below this section, with a live demo.",col));
    c.addView(primary("open the animation studio",col,v->openAnimStudio()));break;
   case "patch_custom_height": case "patch_accessibility":
    c.addView(miniSlider("keyboard height","height",62,135,"%",86,col));break;
   case "patch_split":
    c.addView(miniSlider("split gap","splitGap",0,120," dp",48,col));break;
   case "patch_floating":
    c.addView(miniSlider("floating width","floatWidth",60,100,"%",88,col));
    c.addView(miniSlider("lift off the bottom","floatLift",0,120," dp",24,col));break;
   case "patch_land_height":
    c.addView(miniSlider("landscape height","landHeight",50,120,"%",70,col));
    c.addView(miniSlider("landscape width","landWidth",60,100,"%",100,col));break;
   case "patch_layouts": case "patch_globe": {
    String[] names={"QWERTY","QWERTZ","AZERTY","Dvorak","Colemak"};
    c.addView(dropdown("layoutIdx","letter layout",names,
     Math.max(0,Math.min(4,Prefs.i(this,"layoutIdx",0))),col,
     ii->{Prefs.sp(this).edit().putInt("layoutIdx",ii).apply();toast(names[ii]+" layout on");build();}));
    break; }
   case "patch_onehand":
    c.addView(segmented("shrink it to",new String[]{"off","left","right"},
     Math.max(0,Math.min(2,Prefs.i(this,"oneHand",0))),col,
     ii->{Prefs.sp(this).edit().putInt("oneHand",ii).apply();build();}));break;
   case "vibrate":
    c.addView(miniSlider("spacebar buzz strength","vibSpaceIntensity",1,255,"",170,col));
    c.addView(miniSlider("buzz strength","vibIntensity",10,255,"",120,col));break;
   case "patch_borders":
    c.addView(miniSlider("border width","borderWidth",0,4," dp",1,col));break;
   case "patch_upper_labels":
    c.addView(body("labels only. what you type, autocorrect and suggestions keep their normal case.",col));break;
   case "patch_fast_backspace":
    c.addView(body("hold ⌫ and the delete rate ramps up smooth the longer you hold it. off is a steady repeat. slide left from ⌫ deletes the whole word either way.",col));
    c.addView(miniToggle("slide left from ⌫ deletes the word","patch_swipe_delete",true,col));break;
   case "patch_snippets":
    c.addView(body("built in: ;date ;time ;sig ;clip, then space. yours are edited right below, in typing aids.",col));break;
   case "patch_autofill_inline":
    c.addView(body(autofillStatus(),col));
    c.addView(body("chips come from your password manager, sleekboard never sees your passwords. off means android's classic autofill menu instead.",col));
    c.addView(primary("pick your password manager",col,v->{
     String[] actions={"android.settings.AUTOFILL_SETTINGS","android.settings.CREDENTIAL_PROVIDER"};
     boolean opened=false;
     for(String a:actions){try{startActivity(new Intent(a));opened=true;break;}catch(Exception ignored){}}
     if(!opened)toast("android settings > passwords & autofill, pick your manager");}));
    break;
   case "patch_incognito": case "patch_always_incognito":
    c.addView(body("while incognito is on, nothing is learned and no guesses show. clipboard history pauses too.",col));break;
   case "patch_backup":
    c.addView(body("export and import live right below, in advanced, copy-paste style.",col));break;
   case "patch_voice": case "patch_voice_beep": case "patch_voice_punct":
   case "patch_voice_compact": case "patch_voice_commands":
    c.addView(body(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
      ?"mic permission is on. your phone does the listening, sleekboard stores nothing."
      :"mic permission is off, voice typing needs it.",col));
    if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
     c.addView(primary("allow the mic",col,v->requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},7)));
    break;
   case "patch_emoji": case "patch_favemoji": case "patch_emoji_cats": case "patch_kaomoji":
    c.addView(miniSlider("emoji size","emojiSize",70,160,"%",100,col));
    c.addView(body("hold an emoji to pin it as a favorite. recents and categories are in the panel itself.",col));break;
   default:
    c.addView(body("this one is just on or off, nothing hiding under it.",col));break;
  }
  LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(LinearLayout.VERTICAL);
  wrap.setPadding(dp(10),0,0,0);wrap.addView(c);return wrap;
 }
 void dictionaryCard(int[] col){
  LinearLayout dwc=card(col);dwc.addView(eyebrow("your dictionary",col));
  dwc.addView(body("tap your typed word in the keyboard top bar to add it here, or type a word or email below. tap a word below to remove it.",col));
  EditText dw=new EditText(this);dw.setHint("add a word or email…");dw.setHintTextColor(col[4]);
  dw.setTextColor(col[3]);dw.setTextSize(15);dw.setSingleLine(true);
  dw.setBackground(glass(col[2],0x22FFFFFF,16));dw.setPadding(dp(14),dp(12),dp(14),dp(12));dwc.addView(dw);
  dwc.addView(primary("add to your dictionary",col,v->{
   String w=dw.getText().toString().trim().toLowerCase();
   if(TypingTools.isEmail(w)){
    java.util.List<TypingTools.EmailEntry> entries=TypingTools.learnEmail(
     TypingTools.parseEmails(Prefs.sp(this).getString("savedEmails","")),
     w,System.currentTimeMillis(),50);
    Prefs.sp(this).edit().putString("savedEmails",
     TypingTools.serializeEmails(entries)).apply();
    toast("saved "+w);build();return;}
   if(!w.matches("[a-z']+")){toast("one word, or a full email");return;}
   java.util.Map<String,Integer> mm=new java.util.HashMap<>();
   String raw=Prefs.sp(this).getString("userDict","");
   if(raw!=null&&!raw.isEmpty())for(String e:raw.split(",")){int i=e.lastIndexOf(':');
    if(i>0)try{mm.put(e.substring(0,i),Integer.parseInt(e.substring(i+1)));}catch(Exception ignored){}}
   mm.put(w,99);
   StringBuilder sb=new StringBuilder();
   for(Map.Entry<String,Integer> e:mm.entrySet()){if(sb.length()>0)sb.append(',');sb.append(e.getKey()).append(':').append(e.getValue());}
   Prefs.sp(this).edit().putString("userDict",sb.toString()).apply();
   toast("added \u201c"+w+"\u201d to your dictionary");build();}));
  {
   String raw=Prefs.sp(this).getString("userDict","");
   java.util.TreeMap<String,Integer> words=new java.util.TreeMap<>();
   if(raw!=null&&!raw.isEmpty())for(String e:raw.split(",")){int i=e.lastIndexOf(':');
    if(i>0)try{words.put(e.substring(0,i),Integer.parseInt(e.substring(i+1)));}catch(Exception ignored){}}
   if(words.isEmpty())dwc.addView(body("nothing here yet. type a word on the keyboard and tap it in the top bar.",col));
   {
    java.util.List<String> suspects=new ArrayList<>();
    for(Map.Entry<String,Integer> e:words.entrySet())
     if(TypingTools.likelyMisspelling(e.getKey(),e.getValue(),SleekImeService.DICT_SET,SleekImeService.FIXES)!=null)suspects.add(e.getKey());
    if(!suspects.isEmpty()){
     dwc.addView(body(suspects.size()+" learned word(s) look like accidentally saved misspellings (marked ? below). they are not predicted or protected anymore.",col));
     dwc.addView(primary("forget misspelled learned words",col,v->{
      java.util.Map<String,Integer> mm=new java.util.HashMap<>(words);
      for(String w:suspects)mm.remove(w);
      StringBuilder sb=new StringBuilder();
      for(Map.Entry<String,Integer> e:mm.entrySet()){if(sb.length()>0)sb.append(',');sb.append(e.getKey()).append(':').append(e.getValue());}
      Prefs.sp(this).edit().putString("userDict",sb.toString()).apply();
      toast("forgot "+suspects.size()+" misspelled word(s)");build();}));
    }
   }
   int shownWords=0;
   for(Map.Entry<String,Integer> e:words.entrySet()){
    if(shownWords++>=60){dwc.addView(body("and "+(words.size()-60)+" more, learned as you type.",col));break;}
    final String w=e.getKey();
    String suspect=TypingTools.likelyMisspelling(w,e.getValue(),SleekImeService.DICT_SET,SleekImeService.FIXES);
    TextView row=text((e.getValue()>=90?"★ ":suspect!=null?"? ":"")+w+(suspect!=null?"  →  "+suspect+"?":"")+"   ·   tap to remove",14,col[3],e.getValue()>=90);
    row.setPadding(dp(4),dp(9),dp(4),dp(9));
    row.setOnClickListener(v->{
     java.util.Map<String,Integer> mm=new java.util.HashMap<>(words);mm.remove(w);
     StringBuilder sb=new StringBuilder();
     for(Map.Entry<String,Integer> x:mm.entrySet()){if(sb.length()>0)sb.append(',');sb.append(x.getKey()).append(':').append(x.getValue());}
     Prefs.sp(this).edit().putString("userDict",sb.toString()).apply();
     toast("removed \u201c"+w+"\u201d from your dictionary");build();});
    dwc.addView(row);
   }
  }
  root.addView(dwc);
  // personal dictionary shortcuts (gboard word storage): shortcut -> phrase
  LinearLayout psc=card(col);psc.addView(eyebrow("personal shortcuts",col));
  psc.addView(body("shortcut expands on space, no semicolon: omw = on my way. one per line, shortcut=phrase.",col));
  EditText ps=new EditText(this);ps.setText(Prefs.sp(this).getString("personalShortcuts",""));
  ps.setHint("omw=on my way");ps.setHintTextColor(col[4]);ps.setTextColor(col[3]);
  ps.setTextSize(14);ps.setBackground(glass(col[2],0x22FFFFFF,16));
  ps.setPadding(dp(14),dp(12),dp(14),dp(12));ps.setMinLines(2);psc.addView(ps);
  psc.addView(primary("save shortcuts",col,v->{
   java.util.Map<String,String> mm=TypingTools.parseShortcuts(ps.getText().toString());
   Prefs.sp(this).edit().putString("personalShortcuts",
    TypingTools.serializeShortcuts(mm)).apply();
   toast(mm.size()+" shortcut(s) saved");build();}));
  root.addView(psc);
  // saved emails: frequent addresses learned in normal text fields
  // only. list with counts, tap to delete, clear all.
  LinearLayout em=card(col);em.addView(eyebrow("saved emails",col));
  java.util.List<TypingTools.EmailEntry> emails=
   TypingTools.parseEmails(Prefs.sp(this).getString("savedEmails",""));
  java.util.Collections.sort(emails,(a,b)->Double.compare(
   TypingTools.emailScore(b,System.currentTimeMillis()),
   TypingTools.emailScore(a,System.currentTimeMillis())));
  if(emails.isEmpty())em.addView(body("none yet. type an email in a normal or email/username field and space, enter, or tap next after it — frequent ones get suggested in the top bar and on logins. never learned from password fields, never in incognito, on-device only.",col));
  else em.addView(body("tap an email to delete it. suggested in the top bar and in email/username login fields. on-device only, never learned from password fields.",col));
  for(TypingTools.EmailEntry e:emails){
   final String addr=e.email;
   TextView row=text(addr+"   ·   used "+e.count+"x   ·   tap to delete",14,col[3],false);
   row.setPadding(dp(4),dp(10),dp(4),dp(10));
   row.setOnClickListener(v->{
    java.util.List<TypingTools.EmailEntry> next=new ArrayList<>();
    for(TypingTools.EmailEntry x:TypingTools.parseEmails(
      Prefs.sp(this).getString("savedEmails","")))
     if(!x.email.equals(addr))next.add(x);
    Prefs.sp(this).edit().putString("savedEmails",
     TypingTools.serializeEmails(next)).apply();
    toast("deleted "+addr);build();});
   em.addView(row);
  }
  if(!emails.isEmpty())em.addView(primary("clear saved emails",col,v->{
   Prefs.sp(this).edit().remove("savedEmails").apply();
   toast("saved emails cleared");build();}));
  root.addView(em);
  // blocked corrections manager: fixes you undid stay blocked, and
  // now you can actually see and unblock them.
  LinearLayout bw=card(col);bw.addView(eyebrow("blocked fixes",col));
  String blockedRaw=Prefs.sp(this).getString("blockedWords","");
  java.util.List<String> blocked=new ArrayList<>();
  if(blockedRaw!=null&&!blockedRaw.isEmpty())
   for(String w:blockedRaw.split(","))if(!w.trim().isEmpty())blocked.add(w.trim());
  if(blocked.isEmpty())bw.addView(body("nothing blocked. backspace right after an autocorrect fix and that fix lands here, blocked.",col));
  for(String w:blocked){
   final String ww=w;
   TextView row=text(w.replace(">", " → ")+"   ·   tap to unblock",14,col[3],false);
   row.setPadding(dp(4),dp(9),dp(4),dp(9));
   row.setOnClickListener(v->{
    java.util.List<String> next=new ArrayList<>(blocked);next.remove(ww);
    Prefs.sp(this).edit().putString("blockedWords",String.join(",",next)).apply();
    toast("unblocked \u201c"+ww.replace(">", " → ")+"\u201d");build();});
   bw.addView(row);
  }
  if(!blocked.isEmpty())bw.addView(primary("unblock everything",col,v->{
   Prefs.sp(this).edit().remove("blockedWords").apply();toast("all fixes unblocked");build();}));
  root.addView(bw);
  root.addView(rowButton("⤴","export your words","copies your dictionary",col,v->{
   ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
   cm.setPrimaryClip(ClipData.newPlainText("sleekboard words",Prefs.sp(this).getString("userDict","")));
   toast("dictionary copied");}));
  root.addView(rowButton("⤵","import your words","pastes a dictionary back in",col,v->{
   try{ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
   String txt=cm.getPrimaryClip().getItemAt(0).coerceToText(this).toString().trim();
   if(!txt.matches("[a-z':,0-9 ]*")){toast("that does not look like a sleekboard dictionary");return;}
   // Merge, never blind-overwrite: importing used to wipe every
   // word learned since the export. Keep the higher count.
   java.util.Map<String,Integer> merged=new java.util.HashMap<>();
   for(String src:new String[]{Prefs.sp(this).getString("userDict",""),txt})
    for(String part:src.split(",")){
     String[] f=part.trim().split(":");
     if(f.length<2||!TypingTools.isWordChars(f[0]))continue;
     try{int n=Math.max(1,Math.min(99,Integer.parseInt(f[1].trim())));
      Integer old=merged.get(f[0]);if(old==null||n>old)merged.put(f[0],n);}
     catch(Exception ignored){}}
   StringBuilder sb=new StringBuilder();
   for(Map.Entry<String,Integer> e:merged.entrySet()){if(sb.length()>0)sb.append(',');sb.append(e.getKey()).append(':').append(e.getValue());}
   Prefs.sp(this).edit().putString("userDict",sb.toString()).apply();
   toast("dictionary imported, "+merged.size()+" words kept");build();
   }catch(Exception e){toast("import broke: "+e.getMessage());}}));
 }
 void snippetsCard(int[] col){
  LinearLayout sc=card(col);sc.addView(eyebrow("snippets",col));
  sc.addView(body("built in: ;date ;time ;sig ;clip. yours go ;shortcut=whatever, one per line, then space expands it.",col));
  EditText sn=new EditText(this);sn.setText(Prefs.sp(this).getString("snippets",";addr=Martinez, CA\n;ty=thank you for real"));
  sn.setTextColor(col[3]);sn.setTextSize(14);sn.setBackground(glass(col[2],0x22FFFFFF,16));
  sn.setPadding(dp(14),dp(12),dp(14),dp(12));sn.setMinLines(3);sc.addView(sn);
  sc.addView(primary("save them",col,v->{Prefs.sp(this).edit().putString("snippets",sn.getText().toString()).apply();toast("saved");}));
  root.addView(sc);
 }
 void backupCard(int[] col){
  root.addView(rowButton("⤴","export your setup","copies every setting",col,v->{
   try{org.json.JSONObject o=new org.json.JSONObject();for(Map.Entry<String,?> e:Prefs.sp(this).getAll().entrySet())o.put(e.getKey(),String.valueOf(e.getValue()));
   ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cm.setPrimaryClip(ClipData.newPlainText("sleek",o.toString()));toast("copied, paste it somewhere safe");}catch(Exception e){toast(e.getMessage());}}));
  root.addView(rowButton("⤵","import your setup","pastes settings back in",col,v->{
   try{ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);String s=cm.getPrimaryClip().getItemAt(0).coerceToText(this).toString();
   org.json.JSONObject o=new org.json.JSONObject(s);SharedPreferences.Editor ed=Prefs.sp(this).edit();
   Iterator<String> it=o.keys();while(it.hasNext()){String k=it.next();String val=o.getString(k);
    if(val.equals("true")||val.equals("false"))ed.putBoolean(k,val.equals("true"));
    else try{ed.putInt(k,Integer.parseInt(val));}catch(Exception ex){ed.putString(k,val);}}
   ed.apply();toast("imported, your setup is back");build();}catch(Exception e){toast("nah that didn't import: "+e.getMessage());}}));
  LinearLayout dc=card(col);dc.addView(eyebrow("bug report",col));
  dc.addView(body("plain english, expanded. copy this and send it over.",col));
  final String report=bugReport();
  dc.addView(body(report,col));
  dc.addView(primary("copy bug report",col,v->{
   ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
   cm.setPrimaryClip(ClipData.newPlainText("sleekboard bug report",report));toast("copied, send it over");}));
  root.addView(dc);
  root.addView(rowButton("⌫","forget my words","autocorrect unlearns your words and pairs",col,
   v->{Prefs.sp(this).edit().remove("userDict").remove("bigrams").remove("savedEmails").remove("learnedAt").remove("blockedWords").apply();toast("forgot words, pairs and saved emails");build();}));
  root.addView(rowButton("↺","reset everything","theme, settings, sliders, all back to stock",col,
   v->{RootWatcherService.stop(this);Prefs.sp(this).edit().clear().apply();patchQuery="";themeQuery="";expandedPatch="";openDropdown="";scrollByTab.clear();pendingThemes.clear();pendingDict.clear();rootMessage="";toast("reset done");build();}));
 }
 Switch themedSwitch(int[] col){
  // stock switch tint is android teal and matched nothing. on = theme
  // accent, off = muted, same in patch cards and submenu mini toggles.
  Switch sw=new Switch(this);sw.setShowText(false);
  int[][] states={{android.R.attr.state_checked},{-android.R.attr.state_checked}};
  sw.setThumbTintList(new ColorStateList(states,new int[]{col[5],col[4]}));
  sw.setTrackTintList(new ColorStateList(states,new int[]{alpha(col[5],140),alpha(col[4],85)}));
  return sw;
 }
 View toggleCard(String title,String desc,String key,boolean def,int[] col){
  LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setGravity(Gravity.CENTER_VERTICAL);
  r.setPadding(dp(14),dp(11),dp(10),dp(11));r.setBackground(glass(col[1],0x22FFFFFF,20));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);r.setLayoutParams(lp);
  LinearLayout tx=new LinearLayout(this);tx.setOrientation(LinearLayout.VERTICAL);
  tx.addView(text(title,15,col[3],true));tx.addView(text(desc,12,col[4],false));
  r.addView(tx,new LinearLayout.LayoutParams(0,-2,1));
  Button opt=new Button(this);opt.setText(key.equals(expandedPatch)?"close":"›");
  opt.setAllCaps(false);opt.setTextSize(11);opt.setTextColor(col[5]);
  opt.setBackground(glass(col[2],alpha(col[5],70),14));opt.setPadding(dp(8),dp(4),dp(8),dp(4));
  LinearLayout.LayoutParams op=new LinearLayout.LayoutParams(-2,dp(38));op.rightMargin=dp(6);opt.setLayoutParams(op);
  opt.setOnClickListener(v->{expandedPatch=key.equals(expandedPatch)?"":key;build();});
  r.addView(opt);
  Switch sw=themedSwitch(col);sw.setChecked(Prefs.b(this,key,def));
  sw.setOnCheckedChangeListener((v,c)->{Prefs.sp(this).edit().putBoolean(key,c).apply();
   if(AppearanceTools.isAppearanceKey(key)){Prefs.invalidateColors();build();}});
  r.addView(sw);
  tx.setOnClickListener(v->sw.setChecked(!sw.isChecked()));
  return r;
 }
 View miniToggle(String title,String key,boolean def,int[] col){
  LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setGravity(Gravity.CENTER_VERTICAL);
  r.setPadding(dp(6),dp(8),dp(6),dp(8));
  r.addView(text(title,14,col[3],false),new LinearLayout.LayoutParams(0,-2,1));
  Switch sw=themedSwitch(col);sw.setChecked(Prefs.b(this,key,def));
  sw.setOnCheckedChangeListener((v,cc)->{Prefs.sp(this).edit().putBoolean(key,cc).apply();
   if(AppearanceTools.isAppearanceKey(key)){Prefs.invalidateColors();build();}});r.addView(sw);
  r.setOnClickListener(v->sw.setChecked(!sw.isChecked()));return r;
 }
 View miniSlider(String label,String key,int min,int max,String unit,int def,int[] col){
  // thick sliders everywhere (the thin stock ones were a whole complaint)
  LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(6),dp(8),dp(6),dp(2));
  int cur=Math.max(min,Math.min(max,Prefs.i(this,key,def)));
  LinearLayout head=new LinearLayout(this);head.setOrientation(LinearLayout.HORIZONTAL);head.setGravity(Gravity.CENTER_VERTICAL);
  head.addView(text(label,14,col[3],true),new LinearLayout.LayoutParams(0,-2,1));
  final TextView val=text(" "+cur+unit+" ",12,onAccent(col[5]),true);val.setBackground(fill(col[5],14));
  val.setPadding(dp(10),dp(3),dp(10),dp(3));head.addView(val);c.addView(head);
  SeekBar sb=new SeekBar(this);sb.setMax(max-min);sb.setProgress(cur-min);
  sb.setMinHeight(dp(52));sb.setPadding(dp(18),dp(8),dp(18),dp(8));sb.setSplitTrack(false);
  GradientDrawable trackBg=new GradientDrawable();trackBg.setColor(alpha(col[5],45));trackBg.setCornerRadius(dp(8));
  GradientDrawable trackFill=new GradientDrawable();trackFill.setColor(col[5]);trackFill.setCornerRadius(dp(8));
  android.graphics.drawable.ClipDrawable clip=new android.graphics.drawable.ClipDrawable(
      trackFill,android.view.Gravity.LEFT,android.graphics.drawable.ClipDrawable.HORIZONTAL);
  android.graphics.drawable.LayerDrawable layers=new android.graphics.drawable.LayerDrawable(
      new android.graphics.drawable.Drawable[]{trackBg,clip});
  layers.setId(0,android.R.id.background);layers.setId(1,android.R.id.progress);
  layers.setLayerHeight(0,dp(14));layers.setLayerHeight(1,dp(14));
  layers.setLayerGravity(0,android.view.Gravity.CENTER_VERTICAL);
  layers.setLayerGravity(1,android.view.Gravity.CENTER_VERTICAL);
  sb.setProgressDrawable(layers);
  GradientDrawable thumb=new GradientDrawable();thumb.setShape(GradientDrawable.OVAL);
  thumb.setColor(0xFFFF5CA8);thumb.setStroke(dp(3),col[5]);thumb.setSize(dp(28),dp(28));
  sb.setThumb(thumb);sb.setThumbOffset(dp(15));
  sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar s,int pr,boolean u){int v=Math.max(min,Math.min(max,pr+min));
    Prefs.sp(MainActivity.this).edit().putInt(key,v).apply();val.setText(" "+v+unit+" ");refreshPreview();}
   public void onStartTrackingTouch(SeekBar s){}
   public void onStopTrackingTouch(SeekBar s){}});
  sb.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(54)));
  c.addView(sb);
  LinearLayout foot=new LinearLayout(this);foot.setOrientation(LinearLayout.HORIZONTAL);
  foot.setGravity(Gravity.CENTER_VERTICAL);foot.setPadding(dp(4),0,dp(4),dp(4));
  foot.addView(text(min+unit,10,col[4],false));
  TextView mid=text("default "+def+unit,10,col[4],false);mid.setGravity(Gravity.CENTER);
  foot.addView(mid,new LinearLayout.LayoutParams(0,-2,1));
  foot.addView(text(max+unit,10,col[4],false));
  Button rst=new Button(this);rst.setText("reset");rst.setAllCaps(false);rst.setTextSize(10);
  rst.setTextColor(col[5]);rst.setBackground(glass(col[1],alpha(col[5],70),12));
  rst.setPadding(dp(8),dp(2),dp(8),dp(2));
  LinearLayout.LayoutParams rlp=new LinearLayout.LayoutParams(-2,dp(32));rlp.leftMargin=dp(8);rst.setLayoutParams(rlp);
  rst.setOnClickListener(v->{sb.setProgress(def-min);});
  foot.addView(rst);
  c.addView(foot);return c;
 }
 // ---------- Themes ----------
 // ---------- Themes tab: presets / theme maker / simple ----------
 int themesSubTab(){
  return Math.max(0,Math.min(2,Prefs.i(this,"themesSubTab",0)));}
 View designCard(int[] col){
  LinearLayout c=card(col);c.setBackground(glass(col[2],alpha(col[5],90),24));
  c.addView(eyebrow("design presets",col));
  c.addView(h2("pick your keyboard",col));
  c.addView(body("full presets: key shape, layout, toolbar + background all change together, exactly as pictured. simple themes (next tab) are recolors that wear in classic. your classic setup stays saved underneath every preset.",col));
  int cur=Prefs.designPreset(this);
  for(int n=0;n<DesignTools.ORDER.length;n+=2){
   LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
   LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(8);row.setLayoutParams(rp);
   for(int m=0;m<2&&n+m<DesignTools.ORDER.length;m++){
    final int preset=DesignTools.ORDER[n+m];
    int[] pc=preset==DesignTools.CLASSIC?col
     :preset==DesignTools.CUSTOM?Prefs.makerColors(this)
     :DesignTools.palette(preset);
    LinearLayout b=new LinearLayout(this);b.setOrientation(LinearLayout.VERTICAL);
    b.setPadding(dp(13),dp(11),dp(13),dp(11));
    GradientDrawable bg=glass(pc[0],preset==cur?pc[5]:0x33FFFFFF,18);
    if(preset==cur)bg.setStroke(dp(3),pc[5]);
    b.setBackground(bg);
    LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-2,1);
    bp.leftMargin=dp(3);bp.rightMargin=dp(3);b.setLayoutParams(bp);
    b.addView(text((preset==cur?"● ":"○ ")+DesignTools.NAMES[preset]
     +(preset==DesignTools.TYPE_LAB?" ★ default":""),14,pc[3],true));
    b.addView(text(DesignTools.SUBS[preset],11,pc[4],false));
    View strip=new View(this);strip.setBackground(fill(pc[5],4));
    LinearLayout.LayoutParams stp=new LinearLayout.LayoutParams(-1,dp(5));
    stp.topMargin=dp(8);strip.setLayoutParams(stp);b.addView(strip);
    b.setOnClickListener(v->{
     Prefs.sp(this).edit().putInt("designPreset",preset).apply();
     Prefs.invalidateColors();
     toast(DesignTools.NAMES[preset]+" on — live on your keyboard");
     build();});
    row.addView(b);
   }
   c.addView(row);
  }
  c.addView(miniToggle("banner / background animation","patch_design_anim",true,col));
  c.addView(miniSlider("animation speed","designAnimSpeed",25,300,"%",100,col));
  c.addView(miniSlider("animation intensity","designAnimIntensity",0,150,"%",100,col));
  c.addView(body("marquee strip, rgb wave, neon grid + aurora live in the strip/background only and pause when the keyboard hides — typing never waits on decoration.",col));
  c.addView(miniToggle("3d key press (depress + tilt + shadow)","patch_3d_press",true,col));
  c.addView(miniSlider("3d press intensity","press3dIntensity",0,200,"%",100,col));
  c.addView(body("the pressed cap sinks, tilts toward your touch and its shadow shifts. one key at a time, no typing cost. off = flat press.",col));
  return c;
 }
 View makerSwatches(String label,String key,int def,int[] palette,int[] col){
  LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(LinearLayout.VERTICAL);
  wrap.setPadding(dp(6),dp(8),dp(6),dp(2));
  wrap.addView(text(label,14,col[3],true));
  int cur=Prefs.i(this,key,def);
  for(int r0=0;r0<palette.length;r0+=8){
   LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
   LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,dp(44));rp.topMargin=dp(6);row.setLayoutParams(rp);
   for(int i=r0;i<Math.min(r0+8,palette.length);i++){
    final int cc=palette[i];
    Button b=new Button(this);b.setText(cc==cur?"●":"○");
    b.setTextColor(cc==cur?onAccent(cc):cc);b.setTextSize(15);
    b.setBackground(glass(cc,cc==cur?0xFFFFFFFF:0x33FFFFFF,12));
    LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-1,1);
    bp.leftMargin=dp(3);bp.rightMargin=dp(3);b.setLayoutParams(bp);
    b.setOnClickListener(v->{
     Prefs.sp(this).edit().putInt(key,cc).apply();
     Prefs.invalidateColors();build();});
    row.addView(b);
   }
   wrap.addView(row);
  }
  return wrap;
 }
 String makerSnapshot(){
  return Prefs.i(this,"makerShape",DesignTools.MAKER_DEF_SHAPE)+","
   +Prefs.i(this,"makerBg",DesignTools.MAKER_DEF_BG)+","
   +Prefs.i(this,"makerKey",DesignTools.MAKER_DEF_KEY)+","
   +Prefs.i(this,"makerAccent",DesignTools.MAKER_DEF_ACCENT)+","
   +Prefs.i(this,"makerAnim",DesignTools.MAKER_DEF_ANIM)+","
   +Prefs.i(this,"makerFont",DesignTools.MAKER_DEF_FONT)+","
   +Prefs.i(this,"makerGap",DesignTools.MAKER_DEF_GAP)+","
   +Prefs.i(this,"makerRadius",DesignTools.MAKER_DEF_RADIUS)+","
   +Prefs.i(this,"makerGlow",DesignTools.MAKER_DEF_GLOW);
 }
 void applyMakerSnapshot(String snap){
  try{
   String[] v=snap.split(",");
   if(v.length<9)return;
   Prefs.sp(this).edit()
    .putInt("makerShape",Integer.parseInt(v[0]))
    .putInt("makerBg",Integer.parseInt(v[1]))
    .putInt("makerKey",Integer.parseInt(v[2]))
    .putInt("makerAccent",Integer.parseInt(v[3]))
    .putInt("makerAnim",Integer.parseInt(v[4]))
    .putInt("makerFont",Integer.parseInt(v[5]))
    .putInt("makerGap",Integer.parseInt(v[6]))
    .putInt("makerRadius",Integer.parseInt(v[7]))
    .putInt("makerGlow",Integer.parseInt(v[8]))
    .putInt("designPreset",DesignTools.CUSTOM).apply();
   Prefs.invalidateColors();
  }catch(Exception ignored){}
 }
 View makerCard(int[] col){
  LinearLayout c=card(col);c.setBackground(glass(col[2],alpha(col[5],90),24));
  c.addView(eyebrow("theme maker",col));
  c.addView(h2("build your own keys",col));
  c.addView(body("every control previews live up top. apply wears it on the real keyboard; save keeps up to 3 builds. reset goes back to the starter build.",col));
  c.addView(dropdown("makerShape","keycap shape",DesignTools.MAKER_SHAPES,
   DesignTools.clampMakerShape(Prefs.i(this,"makerShape",DesignTools.MAKER_DEF_SHAPE)),col,
   ii->{Prefs.sp(this).edit().putInt("makerShape",ii).apply();build();}));
  int[] bgPal={0xFF0B0B14,0xFF000000,0xFF0B1030,0xFF171038,0xFF0E2233,0xFF0A0A0B,0xFF12060C,0xFF041414,
   0xFF1A1207,0xFF101820,0xFF200A2E,0xFF0A1A12,0xFF2A0E14,0xFF0D1B2E,0xFF1E1E2E,0xFFF7F3EA};
  int[] keyPal={0xFF23233A,0xFF2A1B4D,0xFF1B2150,0xFF4B2E9E,0xFF1B3448,0xFF141414,0xFF38182A,0xFF0E2E2E,
   0xFF3A2A14,0xFF263238,0xFF4A1A5E,0xFF14532D,0xFF5E1A24,0xFF1E3A5F,0xFF313244,0xFFFFFFFF};
  int[] accPal={0xFFFF5CA8,0xFFFF4B3E,0xFFA86BFF,0xFF22D3EE,0xFF38BDF8,0xFFA3E635,0xFFFFB300,0xFFFF7A45,
   0xFF00E5CC,0xFF4ADE80,0xFFE040FB,0xFF7C4DFF,0xFFFF1744,0xFF00D4FF,0xFFB45CFF,0xFFFFFFFF};
  c.addView(makerSwatches("background color","makerBg",DesignTools.MAKER_DEF_BG,bgPal,col));
  c.addView(makerSwatches("keycap color","makerKey",DesignTools.MAKER_DEF_KEY,keyPal,col));
  c.addView(makerSwatches("accent color","makerAccent",DesignTools.MAKER_DEF_ACCENT,accPal,col));
  c.addView(dropdown("makerAnim","background / animation",DesignTools.MAKER_BACKGROUNDS,
   DesignTools.clampMakerBg(Prefs.i(this,"makerAnim",DesignTools.MAKER_DEF_ANIM)),col,
   ii->{Prefs.sp(this).edit().putInt("makerAnim",ii).apply();build();}));
  c.addView(dropdown("makerFont","font",DesignTools.MAKER_FONTS,
   DesignTools.clampMakerFont(Prefs.i(this,"makerFont",DesignTools.MAKER_DEF_FONT)),col,
   ii->{Prefs.sp(this).edit().putInt("makerFont",ii).apply();build();}));
  c.addView(miniSlider("spacing between keys","makerGap",0,12," dp",DesignTools.MAKER_DEF_GAP,col));
  c.addView(miniSlider("corner radius","makerRadius",0,24," dp",DesignTools.MAKER_DEF_RADIUS,col));
  c.addView(miniSlider("glow","makerGlow",0,100,"%",DesignTools.MAKER_DEF_GLOW,col));
  c.addView(miniToggle("banner / background animation","patch_design_anim",true,col));
  c.addView(miniSlider("animation speed","designAnimSpeed",25,300,"%",100,col));
  c.addView(miniSlider("animation intensity","designAnimIntensity",0,150,"%",100,col));
  boolean wearing=Prefs.designPreset(this)==DesignTools.CUSTOM;
  c.addView(primary(wearing?"✓ wearing my theme":"apply my theme",col,v->{
   Prefs.sp(this).edit().putInt("designPreset",DesignTools.CUSTOM).apply();
   Prefs.invalidateColors();toast("my theme on — live on your keyboard");build();}));
  for(int slot=1;slot<=3;slot++){
   final int sl=slot;
   String saved=Prefs.sp(this).getString("makerSlot"+sl,"");
   LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
   row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(6),dp(6),dp(6),dp(6));
   row.addView(text("saved build "+sl+(saved==null||saved.isEmpty()?" — empty":" — ready"),14,col[3],false),
    new LinearLayout.LayoutParams(0,-2,1));
   Button save=new Button(this);save.setText("save");save.setAllCaps(false);save.setTextSize(13);
   save.setTextColor(col[3]);save.setBackground(glass(col[1],0x33FFFFFF,14));
   save.setLayoutParams(new LinearLayout.LayoutParams(dp(84),dp(48)));
   save.setOnClickListener(v->{
    Prefs.sp(this).edit().putString("makerSlot"+sl,makerSnapshot()).apply();
    toast("saved build "+sl);build();});
   row.addView(save);
   Button apply=new Button(this);apply.setText("apply");apply.setAllCaps(false);apply.setTextSize(13);
   apply.setTextColor(saved==null||saved.isEmpty()?col[4]:onAccent(col[5]));
   apply.setBackground(saved==null||saved.isEmpty()?glass(col[1],0x22FFFFFF,14):fill(col[5],14));
   LinearLayout.LayoutParams alp=new LinearLayout.LayoutParams(dp(84),dp(48));alp.leftMargin=dp(8);
   apply.setLayoutParams(alp);
   apply.setOnClickListener(v->{
    String snap=Prefs.sp(this).getString("makerSlot"+sl,"");
    if(snap==null||snap.isEmpty()){toast("build "+sl+" is empty — save first");return;}
    applyMakerSnapshot(snap);toast("build "+sl+" on");build();});
   row.addView(apply);
   c.addView(row);
  }
  c.addView(primary("reset theme maker",col,v->{
   Prefs.sp(this).edit()
    .putInt("makerShape",DesignTools.MAKER_DEF_SHAPE)
    .putInt("makerBg",DesignTools.MAKER_DEF_BG)
    .putInt("makerKey",DesignTools.MAKER_DEF_KEY)
    .putInt("makerAccent",DesignTools.MAKER_DEF_ACCENT)
    .putInt("makerAnim",DesignTools.MAKER_DEF_ANIM)
    .putInt("makerFont",DesignTools.MAKER_DEF_FONT)
    .putInt("makerGap",DesignTools.MAKER_DEF_GAP)
    .putInt("makerRadius",DesignTools.MAKER_DEF_RADIUS)
    .putInt("makerGlow",DesignTools.MAKER_DEF_GLOW).apply();
   Prefs.invalidateColors();toast("theme maker reset");build();}));
  return c;
 }
 void themes(int[] col){
  sectionHead("themes","presets, maker + simple themes","full design presets and the diy theme maker live here. simple themes are recolors for classic. tap one, it loads live.",col);
  int sub=themesSubTab();
  LinearLayout segWrap=new LinearLayout(this);segWrap.setOrientation(LinearLayout.VERTICAL);
  segWrap.addView(segmented("themes",new String[]{"presets","theme maker","simple themes"},sub,col,
   ii->{Prefs.sp(this).edit().putInt("themesSubTab",ii).apply();build();}));
  root.addView(segWrap);
  LinearLayout hc=card(col);hc.setBackground(glass(col[2],alpha(col[5],110),24));
  hc.addView(eyebrow(sub==1?"theme maker preview":"right now wearing",col));
  hc.addView(text(sub==1?"My Theme":Prefs.themeName(this),19,col[3],true));
  hc.addView(body("simple theme underneath: "+Prefs.simpleThemeName(this)
   +"  •  "+Prefs.THEME_NAMES.length+" built-in simple themes"
   +(Prefs.customThemes(this).isEmpty()?"":" + "+Prefs.customThemes(this).size()+" imported")
   +(Prefs.b(this,"patch_custom_accent",false)?"  •  your custom accent is riding on top":""),col));
  previewHolder=new LinearLayout(this);previewHolder.setOrientation(LinearLayout.VERTICAL);
  previewHolder.addView(previewKeyboard(col,sub==1?DesignTools.CUSTOM:-1));
  hc.addView(previewHolder);
  root.addView(hc);
  if(sub==0){root.addView(designCard(col));return;}
  if(sub==1){root.addView(makerCard(col));return;}
  {
   LinearLayout ac=card(col);ac.addView(eyebrow("custom accent",col));
   ac.addView(body(Prefs.b(this,"patch_custom_accent",false)?"your accent is on, tap a color to change it. it beats the theme accent and monet.":"tap a color and it rides on any theme, monet included.",col));
   int[] palette={0xFFA78BFA,0xFFFF5CA8,0xFF38BDF8,0xFF4ADE80,0xFFFFB300,0xFFFF6B6B,0xFF00E5CC,0xFFFFFFFF};
   int cur=Prefs.i(this,"customAccent",0);
   LinearLayout pr=new LinearLayout(this);pr.setOrientation(LinearLayout.HORIZONTAL);
   LinearLayout.LayoutParams prp=new LinearLayout.LayoutParams(-1,-2);prp.topMargin=dp(10);pr.setLayoutParams(prp);
   for(int c0:palette){final int cc=c0;
    boolean sel=Prefs.b(this,"patch_custom_accent",false)&&cur==cc;
    Button b=new Button(this);b.setText(sel?"●":"○");b.setTextColor(cc);b.setTextSize(20);
    b.setBackground(glass(col[2],sel?cc:0x33FFFFFF,16));
    LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(48),1);bp.leftMargin=dp(3);bp.rightMargin=dp(3);b.setLayoutParams(bp);
    b.setOnClickListener(v->{Prefs.sp(this).edit().putInt("customAccent",cc).putBoolean("patch_custom_accent",true).apply();
     toast("accent loaded");build();});pr.addView(b);}
   ac.addView(pr);
   ac.addView(primary("back to theme accent",col,v->{Prefs.sp(this).edit().putBoolean("patch_custom_accent",false).apply();build();}));
   root.addView(ac);
  }
  customThemesCard(col);
  EditText search=new EditText(this);search.setHint("🔍  search themes…");
  search.setHintTextColor(col[4]);search.setTextColor(col[3]);search.setTextSize(15);search.setSingleLine(true);
  search.setBackground(glass(col[1],alpha(col[5],80),18));search.setPadding(dp(16),dp(13),dp(16),dp(13));
  LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=dp(14);search.setLayoutParams(sp);
  building=true;search.setText(themeQuery);search.setSelection(themeQuery.length());building=false;
  search.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int a,int b,int c){}
   public void onTextChanged(CharSequence s,int a,int b,int c){}
   public void afterTextChanged(Editable s){
    if(building)return;themeQuery=s.toString();wantSearchFocus=true;
    if(searchRun!=null)handler.removeCallbacks(searchRun);
    searchRun=()->build();handler.postDelayed(searchRun,180);
   }});
  root.addView(search);
  if(wantSearchFocus){wantSearchFocus=false;search.post(()->{search.requestFocus();search.setSelection(search.getText().length());});}
  LinkedHashSet<String> cats=new LinkedHashSet<>();cats.add("All");for(String c:Prefs.THEME_CATS)cats.add(c);
  root.addView(chipScroll(new ArrayList<>(cats),themeCat,col,c->{themeCat=c;build();}));
  String q=themeQuery.trim().toLowerCase();
  List<Integer> idxs=new ArrayList<>();
  for(int i=0;i<Prefs.THEME_NAMES.length;i++)
   if((themeCat.equals("All")||themeCat.equals(Prefs.THEME_CATS[i]))
     &&(q.isEmpty()||(Prefs.THEME_NAMES[i]+" "+Prefs.THEME_CATS[i]).toLowerCase().contains(q)))idxs.add(i);
  if(idxs.isEmpty()){
   LinearLayout ec=card(col);ec.addView(h2("no theme matches",col));
   ec.addView(body("shorter search, or clear it and see all "+Prefs.THEME_NAMES.length+".",col));
   ec.addView(primary("clear it",col,v->{themeQuery="";themeCat="All";build();}));root.addView(ec);}
  for(int n=0;n<idxs.size();n+=2){
   LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
   LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(10);row.setLayoutParams(rp);
   row.addView(themeCard(idxs.get(n),col));
   if(n+1<idxs.size())row.addView(themeCard(idxs.get(n+1),col));
   else{View spacer=new View(this);spacer.setLayoutParams(new LinearLayout.LayoutParams(0,1,1));row.addView(spacer);}
   root.addView(row);
  }
 }
 View themeCard(int i,int[] col){
  boolean sel=Prefs.designPreset(this)==DesignTools.CLASSIC&&!Prefs.customThemeActive(this)&&Prefs.theme(this)==i;
  // preview = what you actually get: the selected theme shows its
  // effective colors (amoled/frosted/custom accent/monet applied),
  // the rest show their base palette exactly as they will load.
  int[] tc=Prefs.colorsFor(this,i);
  LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);
  c.setPadding(dp(13),dp(12),dp(13),dp(13));
  GradientDrawable bg=glass(tc[0],sel?tc[5]:0x33FFFFFF,20);
  if(sel)bg.setStroke(dp(3),tc[5]);
  c.setBackground(bg);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(4);lp.rightMargin=dp(4);c.setLayoutParams(lp);
  TextView name=text(Prefs.THEME_NAMES[i],13,tc[3],true);
  name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);c.addView(name);
  c.addView(text(sel?"● on right now":"○ "+Prefs.THEME_CATS[i],11,sel?tc[5]:tc[4],sel));
  LinearLayout prev=new LinearLayout(this);prev.setOrientation(LinearLayout.HORIZONTAL);
  LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,-2);pp.topMargin=dp(8);prev.setLayoutParams(pp);
  for(String k:new String[]{"Q","W","E","⏎"}){
   TextView kv=new TextView(this);kv.setText(k);kv.setGravity(Gravity.CENTER);kv.setTextSize(12);
   boolean enter=k.equals("⏎");
   kv.setTextColor(enter?tc[5]:tc[3]);
   kv.setBackground(enter?fill(AppearanceTools.blendOver(tc[5],tc[1],55),8):glass(tc[1],0x33FFFFFF,8));
   LinearLayout.LayoutParams kl=new LinearLayout.LayoutParams(0,dp(34),1);kl.leftMargin=dp(2);kl.rightMargin=dp(2);kv.setLayoutParams(kl);prev.addView(kv);
  }
  c.addView(prev);
  LinearLayout prev2=new LinearLayout(this);prev2.setOrientation(LinearLayout.HORIZONTAL);
  LinearLayout.LayoutParams pp2=new LinearLayout.LayoutParams(-1,-2);pp2.topMargin=dp(4);prev2.setLayoutParams(pp2);
  TextView space=new TextView(this);space.setText("SleekBoard");space.setGravity(Gravity.CENTER);space.setTextSize(10);
  space.setTextColor(tc[4]);space.setBackground(glass(tc[1],0x33FFFFFF,8));
  LinearLayout.LayoutParams sl=new LinearLayout.LayoutParams(0,dp(26),3);sl.leftMargin=dp(2);sl.rightMargin=dp(2);space.setLayoutParams(sl);prev2.addView(space);
  TextView pill=new TextView(this);pill.setText("the");pill.setGravity(Gravity.CENTER);pill.setTextSize(10);
  pill.setTextColor(tc[3]);pill.setBackground(fill(AppearanceTools.blendOver(tc[5],tc[0],64),13));
  LinearLayout.LayoutParams pl=new LinearLayout.LayoutParams(0,dp(26),1);pl.leftMargin=dp(2);pl.rightMargin=dp(2);pill.setLayoutParams(pl);prev2.addView(pill);
  c.addView(prev2);
  View strip=new View(this);strip.setBackground(fill(tc[5],4));
  LinearLayout.LayoutParams stp=new LinearLayout.LayoutParams(-1,dp(5));strip.setLayoutParams(stp);
  LinearLayout.LayoutParams stp2=new LinearLayout.LayoutParams(-1,dp(5));stp2.topMargin=dp(10);strip.setLayoutParams(stp2);c.addView(strip);
  c.setOnClickListener(v->{Prefs.sp(this).edit().putInt("theme",i).putBoolean("customThemeActive",false).putInt("designPreset",DesignTools.CLASSIC).apply();Prefs.invalidateColors();toast(Prefs.THEME_NAMES[i]+" loaded in classic");build();});
  return c;
 }
 String bugReport(){
  boolean mic=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
  String en="",cur="";
  try{en=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_INPUT_METHODS);
      cur=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);}catch(Exception ignored){}
  boolean enabled=en!=null&&en.contains(getPackageName());
  boolean current=cur!=null&&cur.contains(getPackageName());
  StringBuilder off=new StringBuilder();
  for(String[] p:SETTINGS)if(!Prefs.b(this,p[2],p[3].equals("1"))){if(off.length()>0)off.append(", ");off.append(p[1]);}
  String raw=Prefs.sp(this).getString("userDict","");int dict=(raw==null||raw.isEmpty())?0:raw.split(",").length;
  String clips=Prefs.sp(this).getString("clipHistory","");int clipN=(clips==null||clips.isEmpty())?0:clips.split("\u0001").length;
  return "SleekBoard bug report\n"
   +"Version: v0.20.0 (build 40), package com.sleekkeyboard.app\n"
   +"Phone: "+android.os.Build.MANUFACTURER+" "+android.os.Build.MODEL+", Android "+android.os.Build.VERSION.RELEASE+" (API "+android.os.Build.VERSION.SDK_INT+")\n"
   +"Keyboard turned on in Android settings: "+(enabled?"yes":"no — home tab, step 1")+"\n"
   +"Currently selected as your keyboard: "+(current?"yes":"no — home tab, step 2")+"\n"
   +"Design preset: "+Prefs.themeName(this)+" • simple theme underneath: "+Prefs.simpleThemeName(this)+"\n"
   +"Settings on: "+countOn()+" out of "+SETTINGS.length+(off.length()>0?"\nSettings off: "+off:"\nSettings off: none, all on")+"\n"
   +"Key press animation: "+ANIM_NAMES[Math.max(0,Math.min(ANIM_NAMES.length-1,Prefs.i(this,"animStyle",0)))]+", color mode "+Prefs.i(this,"animColorMode",0)+", speed "+Prefs.i(this,"animSpeed",200)+"%\n"
   +"Prediction (next-word guesses): "+(Prefs.b(this,"patch_prediction",true)?"on":"off")
   +", suggestions: "+(Prefs.b(this,"suggestions",true)?"on":"off")
   +", autocorrect: "+(Prefs.b(this,"patch_autocorrect",true)?"on":"off")+"\n"
   +"Toolbar: "+(Prefs.b(this,"patch_hub_toolbar",true)&&HubTools.toolbarMode(Prefs.sp(this).contains("toolbarStyle")?Prefs.i(this,"toolbarStyle",0):null)==0?"one hub button":"pinned buttons")+", clipboard button: "+(Prefs.b(this,"patch_clip_toolbar",true)?"on":"off")
   +", toolbar quick actions: "+(Prefs.b(this,"patch_toolbar_menu",true)?"on":"off")
   +", toolbar icons: "+Prefs.i(this,"toolbarCount",5)+"\n"
   +"Size: height "+Prefs.i(this,"height",86)+"%, key text "+Prefs.i(this,"keyText",94)
   +"%, gap "+Prefs.i(this,"gap",3)+"dp, corners "+Prefs.i(this,"corner",10)+"dp, one-hand "
   +new String[]{"off","left","right"}[Math.max(0,Math.min(2,Prefs.i(this,"oneHand",0)))]+"\n"
   +"Microphone permission: "+(mic?"allowed":"not allowed — voice typing will not work until you allow it")+"\n"
   +"Autofill: "+autofillStatus()+"\n"
   +"Your dictionary words: "+dict+", saved clips: "+clipN+" (contents never leave your phone)\n"
   +"Root extras: "+(Prefs.b(this,"rootEnabled",false)?"on":"off")
   +", root tab: "+(Prefs.b(this,"showRootTab",false)?"shown":"hidden")
   +", last root check: "+(safeString("rootStatusText","not checked yet"))+"\n"
   +"Internet: none. SleekBoard has no internet permission at all.\n"
   +"Typing diagnostics:\n"+TypingTools.Diag.report()+"\nWhat went wrong: (write it here)";
 }
 View presetBtn(String title,String sub,int[] col,View.OnClickListener l){
  LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setGravity(Gravity.CENTER);
  c.setPadding(dp(4),dp(12),dp(4),dp(12));c.setBackground(glass(col[2],0x22FFFFFF,16));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(3);lp.rightMargin=dp(3);c.setLayoutParams(lp);
  TextView t=text(title,14,col[3],true);t.setGravity(Gravity.CENTER);c.addView(t);
  TextView s=text(sub,10,col[4],false);s.setGravity(Gravity.CENTER);c.addView(s);
  c.setOnClickListener(l);return c;
 }
 void updateStatus(){try{String en=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_INPUT_METHODS);
  String cur=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);
  if(cur!=null&&cur.contains(getPackageName()))status.setText("✓ sleekboard is your keyboard");
  else if(en!=null&&en.contains(getPackageName()))status.setText("✓ it's on — one more tap to switch");
  else status.setText("not on yet — two taps below");}catch(Exception e){status.setText(e.getMessage());}}
 TextView text(String s,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);t.setTypeface(Prefs.typeface(this,bold));t.setPadding(0,dp(3),0,dp(3));return t;}
 void preset(int h,int kt,int g,int b){Prefs.sp(this).edit().putInt("height",h).putInt("keyText",kt).putInt("gap",g).putInt("bottom",b).apply();toast("preset on");build();}
 void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}


 // =====================================================================
 // Dev tab (v0.15.2). Diagnostics, overlays, test bench, safe mode.
 // Everything off by default, hideable, zero typing cost when off.
 // Never shows password/secure text, credentials or clip contents.
 // =====================================================================
 static final String[] DEV_SENSITIVE_KEYS={
  "clipHistory","clipPinned","clipTimes","userDict","bigrams","snippets",
  "savedEmails","learnedAt","blockedWords","noSuggestApps",
  "rootThemeScanCache","rootStatusText","devErrorLog","customThemes"};
 boolean devSensitiveKey(String k){
  for(String x:DEV_SENSITIVE_KEYS)if(x.equals(k))return true;
  return k.toLowerCase().contains("password")||k.toLowerCase().contains("token");
 }
 String hexColor(int c){return String.format("#%08X",c);}
 void devTab(int[] col){
  sectionHead("dev","the workshop","diagnostics and test benches. everything here starts off, costs nothing while off, and never shows passwords or clip contents.",col);
  // live diagnostics
  LinearLayout dc=card(col);dc.setBackground(glass(col[2],alpha(col[5],90),24));
  dc.addView(eyebrow("live keyboard diagnostics",col));
  float frameMs=SleekImeService.devFrameMs;
  dc.addView(body(
   "frame time (avg): "+(frameMs==0?"no data yet — turn on frame stats, open the keyboard, type":String.format("%.2f ms (~%d fps)",frameMs,frameMs>0?Math.round(1000f/Math.max(1f,frameMs)):0))
   +"\nworst frame: "+String.format("%.2f ms",SleekImeService.devWorstMs)
   +"\ndraws: "+SleekImeService.devDraws
   +"  •  animation repaints: "+SleekImeService.devTickerInvalidates
   +"\nactive animations: "+SleekImeService.devActiveAnims
   +"\nlast pressed key: "+(SleekImeService.devLastKey.isEmpty()?"none yet":SleekImeService.devLastKey)
   +"\npreset: "+ANIM_NAMES[Math.max(0,Math.min(ANIM_NAMES.length-1,Prefs.i(this,"animStyle",0)))]
   +"  •  speed "+Prefs.i(this,"animSpeed",200)+"%  •  intensity "+Prefs.i(this,"animIntensity",100)+"%  •  glow "+Prefs.i(this,"animGlow",100)+"%"
   +"\ngeometry: "+(SleekImeService.devGeometry.isEmpty()?"no data yet":SleekImeService.devGeometry),col));
  dc.addView(miniToggle("collect frame stats","dev_frame_stats",false,col));
  dc.addView(secondary("refresh numbers",col,v->build()));
  dc.addView(secondary("reset counters",col,v->{
   SleekImeService.devDraws=0;SleekImeService.devTickerInvalidates=0;
   SleekImeService.devFrameMs=0;SleekImeService.devWorstMs=0;build();}));
  root.addView(dc);
  // navigation mode / insets
  LinearLayout nvc=card(col);
  nvc.addView(eyebrow("navigation mode / bottom insets",col));
  nvc.addView(body(navReadout()
   +(SleekImeService.devNavState.isEmpty()?"":"\nime last insets:\n"+SleekImeService.devNavState),col));
  nvc.addView(segmented("navigation mode override",new String[]{"auto","gesture","buttons"},
    navOverridePref(),col,
    ii->{Prefs.sp(this).edit().putInt("navModeOverride",ii).apply();build();}));
  nvc.addView(secondary("refresh insets",col,v->build()));
  root.addView(nvc);
  // theme effective colors + contrast
  LinearLayout tc=card(col);
  tc.addView(eyebrow("theme effective colors",col));
  tc.addView(h2(Prefs.themeName(this),col));
  String[] roles={"bg","key","special/pressed","text","muted","accent"};
  for(int i=0;i<6;i++){
   LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
   row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(3),0,dp(3));
   View sw=new View(this);sw.setBackground(glass(col[i],0x44FFFFFF,8));
   LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(dp(44),dp(22));slp.rightMargin=dp(10);
   sw.setLayoutParams(slp);row.addView(sw);
   row.addView(text(roles[i]+"  "+hexColor(col[i]),13,col[3],false));
   tc.addView(row);
  }
  tc.addView(body("contrast — text/key "+String.format("%.2f",AppearanceTools.contrast(col[3],col[1]))
   +"  •  text/pressed "+String.format("%.2f",AppearanceTools.contrast(col[3],col[2]))
   +"  •  muted/bg "+String.format("%.2f",AppearanceTools.contrast(col[4],col[0]))
   +"  •  accent/bg "+String.format("%.2f",AppearanceTools.contrast(col[5],col[0]))
   +"\npreview vs ime colors: preview "+hexColor(col[0])+" "+hexColor(col[1])+" "+hexColor(col[5])
   +"\nime last drawn: "+(SleekImeService.devImeColors.isEmpty()?"open the keyboard with frame stats on":SleekImeService.devImeColors),col));
  tc.addView(previewKeyboard(col));
  root.addView(tc);
  // overlays + experimental flags
  LinearLayout oc=card(col);
  oc.addView(eyebrow("visual debug overlays",col));
  oc.addView(body("drawn on the real keyboard. off by default, and safe mode kills them all at once.",col));
  oc.addView(miniToggle("key bounds / hitboxes","dev_overlay_bounds",false,col));
  oc.addView(miniToggle("toolbar + suggestion bounds","dev_overlay_toolbar",false,col));
  oc.addView(miniToggle("animation layer bounds","dev_overlay_anim",false,col));
  oc.addView(miniToggle("touch points","dev_overlay_touch",false,col));
  oc.addView(eyebrow("experimental flags (each one really does something)",col));
  oc.addView(miniToggle("multi-key animations (off = one at a time)","dev_multi_anim",true,col));
  oc.addView(miniToggle("partial repaint (off = full keyboard redraw)","dev_partial_repaint",true,col));
  oc.addView(miniToggle("bigger hit tolerance between keys","dev_big_hitbox",false,col));
  root.addView(oc);
  // typing / clipboard / autofill state
  LinearLayout yc=card(col);
  yc.addView(eyebrow("typing debug",col));
  yc.addView(miniToggle("collect typing state","dev_typing_debug",false,col));
  yc.addView(body(SleekImeService.devTyping.isEmpty()
   ?"no snapshot yet. turn it on, type somewhere normal, come back. password and secure fields always show as hidden."
   :SleekImeService.devTyping,col));
  yc.addView(eyebrow("clipboard + autofill state (no contents)",col));
  yc.addView(body(SleekImeService.devClipState.isEmpty()
   ?"no snapshot yet — same switch as typing debug."
   :SleekImeService.devClipState,col));
  yc.addView(secondary("refresh snapshot",col,v->build()));
  root.addView(yc);
  // animation test bench
  LinearLayout ac=card(col);ac.setBackground(glass(col[2],alpha(col[5],90),24));
  ac.addView(eyebrow("animation / theme test bench",col));
  AnimDemoView demo=new AnimDemoView(col);
  demo.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(130)));
  ac.addView(demo);
  ac.addView(body("rapid-press check: open the keyboard and drum both thumbs across a row. every press should flood/scale on its own, settle on release, and no key should wear a second outline. palettes:",col));
  for(int i=0;i<Prefs.ANIM_PALETTE_NAMES.length;i++){
   ac.addView(text(Prefs.ANIM_PALETTE_NAMES[i],12,col[4],true));
   ac.addView(paletteStrip(i,col));
  }
  ac.addView(primary("open animation studio",col,v->openAnimStudio()));
  root.addView(ac);
  // safe mode + resets
  LinearLayout sc=card(col);
  sc.addView(eyebrow("safe mode + resets",col));
  sc.addView(body("safe mode disables key press animations and dev overlays without touching your settings. turn it off and everything comes back exactly as it was.",col));
  sc.addView(miniToggle("safe mode","dev_safe_mode",false,col));
  sc.addView(buttonPair(col,"reset appearance only",v->confirm("reset appearance?",
   "theme, accent, frosted, amoled, glow and animation choices go back to stock. position and layout stay exactly as they are.",
   "reset appearance",()->{
    SharedPreferences.Editor ed=Prefs.sp(this).edit();
    for(String k:AppearanceTools.APPEARANCE_KEYS)ed.remove(k);
    ed.apply();toast("appearance reset, position untouched");build();}),
   "reset position only",v->confirm("reset position?",
   "height, one-hand, floating, toolbar, layout and spacebar position settings go back to stock. theme and animations stay.",
   "reset position",()->{
    SharedPreferences.Editor ed=Prefs.sp(this).edit();
    for(String k:AppearanceTools.POSITION_KEYS)ed.remove(k);
    ed.apply();toast("position reset, theme untouched");build();})));
  root.addView(sc);
  // preference inspector
  LinearLayout pc=card(col);
  pc.addView(eyebrow("preference inspector",col));
  pc.addView(body("every stored setting except sensitive ones (clips, dictionary, snippets, root caches, error log are excluded from view and export).",col));
  java.util.Map<String,?> all=Prefs.sp(this).getAll();
  java.util.List<String> keys=new ArrayList<>(all.keySet());
  Collections.sort(keys);
  StringBuilder sb=new StringBuilder();
  for(String k:keys){
   if(devSensitiveKey(k)){sb.append(k).append(" = <excluded>\n");continue;}
   sb.append(k).append(" = ").append(String.valueOf(all.get(k))).append("\n");
  }
  TextView prefView=text(sb.toString().trim(),11,col[4],false);
  prefView.setTextIsSelectable(true);pc.addView(prefView);
  pc.addView(buttonPair(col,"copy export",v->{
    StringBuilder ex=new StringBuilder();
    for(String k:keys)if(!devSensitiveKey(k))
     ex.append(k).append("=").append(String.valueOf(all.get(k))).append("\n");
    copyText("sleekboard dev prefs",ex.toString());},
   "import from clipboard",v->devImportPrefs(col)));
  root.addView(pc);
  // error log + detailed report
  LinearLayout ec=card(col);
  ec.addView(eyebrow("error log",col));
  String log=Prefs.sp(this).getString("devErrorLog","");
  TextView logView=text(log==null||log.isEmpty()?"nothing logged. good.":log,11,col[4],false);
  logView.setTextIsSelectable(true);ec.addView(logView);
  ec.addView(buttonPair(col,"copy error log",v->copyText("sleekboard error log",log==null?"":log),
   "clear error log",v->{Prefs.sp(this).edit().remove("devErrorLog").apply();build();}));
  ec.addView(eyebrow("detailed report (expanded)",col));
  TextView report=text(bugReport(),11,col[4],false);
  report.setTextIsSelectable(true);ec.addView(report);
  ec.addView(secondary("copy detailed report",col,v->copyText("sleekboard bug report",bugReport())));
  root.addView(ec);
  // hide tab
  LinearLayout hc=card(col);
  hc.addView(body("done poking around? hide this tab. bring it back in settings > advanced.",col));
  hc.addView(primary("hide dev tab",col,v->{
   Prefs.sp(this).edit().putBoolean("showDevTab",false).apply();tab="Home";build();}));
  root.addView(hc);
 }
 void devImportPrefs(int[] col){
  try{
   ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
   if(cm==null||cm.getPrimaryClip()==null||cm.getPrimaryClip().getItemCount()==0){
    toast("clipboard is empty");return;}
   String raw=cm.getPrimaryClip().getItemAt(0).coerceToText(this).toString();
   java.util.Map<String,?> current=Prefs.sp(this).getAll();
   SharedPreferences.Editor ed=Prefs.sp(this).edit();
   int applied=0,skipped=0;
   for(String line:raw.split("\\R")){
    int eq=line.indexOf('=');
    if(eq<=0){skipped++;continue;}
    String k=line.substring(0,eq).trim(),v=line.substring(eq+1).trim();
    if(devSensitiveKey(k)||!current.containsKey(k)){skipped++;continue;}
    Object cur=current.get(k);
    try{
     if(cur instanceof Boolean)ed.putBoolean(k,Boolean.parseBoolean(v));
     else if(cur instanceof Integer)ed.putInt(k,Integer.parseInt(v));
     else if(cur instanceof Long)ed.putLong(k,Long.parseLong(v));
     else if(cur instanceof Float)ed.putFloat(k,Float.parseFloat(v));
     else if(cur instanceof String)ed.putString(k,v);
     else{skipped++;continue;}
     applied++;
    }catch(Exception e){skipped++;}
   }
   ed.apply();
   toast("imported "+applied+" settings, skipped "+skipped);
   build();
  }catch(Exception e){toast("import broke: "+e.getMessage());}
 }

 // =====================================================================
 // Root tab (v0.15.0, crash-hardened in v0.15.1). Optional, off by default, explicit actions only.
 // No su on launch, on resume, or in the background. The only background
 // root use is the opt-in per-app watcher, and only on an actual app
 // change where the rule keyboard differs from the current keyboard.
 // =====================================================================
 static class ImeItem{
  String label="",pkg="",component="";
  boolean enabled=false,current=false,packageDisabled=false;
 }
 java.util.List<ImeItem> listImesCached(){
  if(imeCache==null)imeCache=listImes();
  return imeCache;
 }
 java.util.List<ImeItem> listImes(){
  // Page construction calls this once per build (cached above). Every
  // binder/package read is guarded with Throwable, not just Exception:
  // on a new android version a removed/changed api throws an Error,
  // and that must never take the whole root tab down with it.
  java.util.LinkedHashMap<String,ImeItem> map=new java.util.LinkedHashMap<>();
  String current=null;java.util.List<String> enabled=new ArrayList<>();
  try{current=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);}catch(Throwable ignored){}
  try{enabled=RootTools.parseEnabledImes(
   Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_INPUT_METHODS));}catch(Throwable ignored){}
  try{
   InputMethodManager imm=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
   java.util.List<InputMethodInfo> infos=imm==null?null:imm.getInputMethodList();
   if(infos!=null)for(InputMethodInfo info:infos){
    try{
     if(info==null||info.getId()==null||info.getPackageName()==null)continue;
     if(!RootTools.validComponent(info.getId()))continue;
     ImeItem item=new ImeItem();item.component=info.getId();item.pkg=info.getPackageName();
     try{item.label=String.valueOf(info.loadLabel(getPackageManager()));}catch(Throwable e){item.label=item.pkg;}
     if(item.label==null||item.label.trim().isEmpty()||item.label.equals("null"))item.label=item.pkg;
     item.enabled=enabled.contains(item.component);
     item.current=item.component.equals(current);
     map.put(item.component,item);
    }catch(Throwable ignored){}
   }
  }catch(Throwable ignored){}
  try{
   Intent intent=new Intent("android.view.InputMethod");
   // no GET_META_DATA: metadata bundles bloat the binder reply and
   // nothing here reads them. disabled components still listed so a
   // package-disabled keyboard can be re-enabled from this tab.
   java.util.List<ResolveInfo> found=getPackageManager().queryIntentServices(intent,
    PackageManager.MATCH_DISABLED_COMPONENTS);
   if(found!=null)for(ResolveInfo ri:found){
    try{
     if(ri==null||ri.serviceInfo==null)continue;
     String pkg=ri.serviceInfo.packageName;
     String cls=ri.serviceInfo.name;
     if(pkg==null||cls==null)continue;
     String shortCls=cls.startsWith(pkg+".")?cls.substring(pkg.length()):cls;
     String component=pkg+"/"+shortCls;
     if(!RootTools.validComponent(component))continue;
     ImeItem item=map.get(component);
     if(item==null){
      item=new ImeItem();item.component=component;item.pkg=pkg;
      try{item.label=String.valueOf(ri.loadLabel(getPackageManager()));}catch(Throwable e){item.label=pkg;}
      if(item.label==null||item.label.trim().isEmpty()||item.label.equals("null"))item.label=pkg;
      item.enabled=enabled.contains(component);
      item.current=component.equals(current);
      map.put(component,item);
     }
     try{
      ApplicationInfo ai=getPackageManager().getApplicationInfo(pkg,0);
      item.packageDisabled=ai!=null&&!ai.enabled;
     }catch(Throwable ignored){}
    }catch(Throwable ignored){}
   }
  }catch(Throwable ignored){}
  java.util.List<ImeItem> out=new ArrayList<>(map.values());
  out.sort((a,b)->{
   if(a.current!=b.current)return a.current?-1:1;
   if(a.enabled!=b.enabled)return a.enabled?-1:1;
   String la=a.label==null?a.pkg:a.label,lb=b.label==null?b.pkg:b.label;
   if(la==null)la="";if(lb==null)lb="";
   return la.compareToIgnoreCase(lb);
  });
  if(out.size()>100)out=new ArrayList<>(out.subList(0,100));
  return out;
 }
 String ownImeComponent(){
  for(ImeItem item:listImesCached())if(getPackageName().equals(item.pkg))return item.component;
  return getPackageName()+"/.SleekImeService";
 }
 ImeItem selectedImeItem(java.util.List<ImeItem> items){
  if(items.isEmpty())return null;
  for(ImeItem item:items)if(item.component.equals(selectedIme))return item;
  for(ImeItem item:items)if(getPackageName().equals(item.pkg)){selectedIme=item.component;return item;}
  selectedIme=items.get(0).component;
  return items.get(0);
 }
 Button secondary(String s,int[] col,View.OnClickListener l){
  Button b=new Button(this);b.setText(s);b.setTextColor(col[3]);b.setAllCaps(false);
  b.setTextSize(13);b.setTypeface(Prefs.typeface(this,true));
  b.setBackground(glass(col[2],0x33FFFFFF,16));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
  lp.topMargin=dp(6);b.setLayoutParams(lp);b.setPadding(dp(10),dp(10),dp(10),dp(10));
  b.setOnClickListener(l);return b;
 }
 LinearLayout buttonPair(int[] col,String left,View.OnClickListener ll,String right,View.OnClickListener rl){
  LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
  Button a=secondary(left,col,ll),b=secondary(right,col,rl);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
  lp.topMargin=dp(6);lp.rightMargin=dp(4);a.setLayoutParams(lp);
  LinearLayout.LayoutParams lp2=new LinearLayout.LayoutParams(0,-2,1);
  lp2.topMargin=dp(6);lp2.leftMargin=dp(4);b.setLayoutParams(lp2);
  row.addView(a);row.addView(b);return row;
 }
 View rootToggle(String title,String desc,String key,boolean def,int[] col,
                 java.util.function.Consumer<Boolean> after){
  LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
  row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(8),0,dp(8));
  LinearLayout tx=new LinearLayout(this);tx.setOrientation(LinearLayout.VERTICAL);
  tx.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
  tx.addView(text(title,15,col[3],true));
  if(desc!=null&&!desc.isEmpty())tx.addView(text(desc,12,col[4],false));
  row.addView(tx);
  Switch sw=themedSwitch(col);sw.setChecked(Prefs.b(this,key,def));
  sw.setOnCheckedChangeListener((v,on)->{
   Prefs.sp(this).edit().putBoolean(key,on).apply();
   if(after!=null)after.accept(on);
  });
  row.addView(sw);
  return row;
 }
 void confirm(String title,String message,String positive,Runnable action){
  try{
   new AlertDialog.Builder(this)
    .setTitle(title).setMessage(message)
    .setNegativeButton("never mind",null)
    .setPositiveButton(positive,(d,w)->{try{action.run();}catch(Throwable t){rootMessage="that did not work: "+RootTools.plainError(t);build();}})
    .show();
  }catch(Throwable t){
   rootMessage="could not show the confirm dialog: "+RootTools.plainError(t);
   build();
  }
 }
 boolean rootGate(){
  if(rootBusy){toast("one root thing at a time");return false;}
  if(!Prefs.b(this,"rootEnabled",false)){
   rootMessage="root extras are off. turn them on above, then tap test root. nothing has asked for su.";
   toast("turn root extras on first");
   build();
   return false;
  }
  return true;
 }
 void logRoot(String action,String result){
  Prefs.sp(this).edit()
   .putString("rootLastAction",action)
   .putString("rootLastResult",result==null?"":result)
   .putLong("rootLastAt",System.currentTimeMillis()).apply();
 }
 void runRootAsync(String action,String command,int timeoutSeconds,
                   java.util.function.Consumer<RootTools.Result> done){
  if(rootBusy){toast("one root thing at a time");return;}
  rootBusy=true;rootMessage=action+"…";
  build();
  new Thread(()->{
   RootTools.Result result;
   try{result=RootTools.runRoot(command,timeoutSeconds);}
   catch(Throwable e){result=new RootTools.Result(false,-1,"",RootTools.plainError(e),false);}
   final RootTools.Result finalResult=result;
   new Handler(Looper.getMainLooper()).post(()->{
    rootBusy=false;
    try{
     logRoot(action,finalResult.ok?"done":finalResult.error);
     if(isFinishing())return;
     if(done!=null)done.accept(finalResult);
     else rootMessage=finalResult.ok?action+" done.":action+" did not work: "+finalResult.error;
    }catch(Throwable t){
     // grant/deny either way, a callback bug must not crash the app
     rootMessage=action+" finished, but showing the result hit a problem: "+RootTools.plainError(t);
    }
    build();
   });
  }).start();
 }
 boolean isSystemApp(){
  try{
   ApplicationInfo ai=getApplicationInfo();
   return ai!=null&&(ai.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0;
  }catch(Throwable e){return false;}
 }
 String appVersionName(){
  try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
  catch(Throwable e){return "0.18.7";}
 }
 int appVersionCode(){
  try{
   if(Build.VERSION.SDK_INT>=28)return (int)getPackageManager().getPackageInfo(getPackageName(),0).getLongVersionCode();
   return getPackageManager().getPackageInfo(getPackageName(),0).versionCode;
  }catch(Throwable e){return 19;}
 }
 // Cached root state is read back on every root page build. A value
 // written by an older build or a backup import with the wrong type
 // throws ClassCastException from SharedPreferences; that must read
 // as "not set", never as a crash.
 String safeString(String key,String def){
  try{String v=Prefs.sp(this).getString(key,def);return v==null?def:v;}
  catch(Throwable t){return def;}
 }
 long safeLong(String key,long def){
  try{return Prefs.sp(this).getLong(key,def);}catch(Throwable t){return def;}
 }
 void rootErrorCard(String where,Throwable t,int[] col){
  LinearLayout c=card(col);
  c.addView(eyebrow("that bit broke, the rest is fine",col));
  c.addView(h2(where+" could not load",col));
  c.addView(body("sleekboard caught it instead of crashing. nothing ran as root and nothing was changed. "
   +"the detail below is the actual error — copy it and send it over if it keeps happening.",col));
  StringBuilder detail=new StringBuilder();
  detail.append(t.getClass().getName());
  if(t.getMessage()!=null)detail.append(": ").append(t.getMessage());
  StackTraceElement[] frames=t.getStackTrace();
  for(int i=0;i<Math.min(8,frames.length);i++)detail.append("\n  at ").append(frames[i]);
  final String detailText=detail.toString();
  TextView dv=text(detailText,11,col[4],false);
  dv.setTypeface(Typeface.MONOSPACE);dv.setTextIsSelectable(true);
  c.addView(dv);
  c.addView(buttonPair(col,"copy error",v->{
   try{
    ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
    if(cm!=null)cm.setPrimaryClip(ClipData.newPlainText("sleekboard root error",where+"\n"+detailText));
    toast("error copied");
   }catch(Throwable ignored){toast("could not copy");}
  },"try again",v->build()));
  root.addView(c);
 }
 void safeRootCard(String where,Runnable cardBuilder,int[] col){
  // Each root card builds alone. One bad enumeration or cached-data
  // parse shows an inline error card; the rest of the tab still opens.
  try{cardBuilder.run();}
  catch(Throwable t){rootErrorCard(where,t,col);}
 }
 void rootTab(int[] col){
  sectionHead("optional, off by default","root","no su until you tap something. every command is fixed and whitelisted.",col);
  if(rootBusy){
   LinearLayout busy=card(col);busy.addView(eyebrow("working",col));
   busy.addView(body(rootMessage.isEmpty()?"root action running…":rootMessage,col));
   root.addView(busy);
  }else if(!rootMessage.isEmpty()){
   LinearLayout msg=card(col);msg.addView(eyebrow("last thing",col));
   msg.addView(body(rootMessage,col));
   msg.addView(secondary("clear message",col,v->{rootMessage="";build();}));
   root.addView(msg);
  }
  safeRootCard("root status",()->rootStatusCard(col),col);
  safeRootCard("keyboard manager",()->keyboardManagerCard(col),col);
  safeRootCard("per-app rules",()->perAppRulesCard(col),col);
  safeRootCard("theme import",()->themeImportCard(col),col);
  safeRootCard("dictionary import",()->rootDictionaryCard(col),col);
  safeRootCard("module manager",()->modulesCard(col),col);
  safeRootCard("system-app helper",()->systemAppCard(col),col);
  safeRootCard("backup / restore",()->rootBackupCard(col),col);
  safeRootCard("diagnostics",()->diagnosticsCard(col),col);
 }
 void rootStatusCard(int[] col){
  LinearLayout c=card(col);
  c.addView(eyebrow("root status",col));
  c.addView(h2(Prefs.b(this,"rootEnabled",false)?"root extras are on":"root extras are off",col));
  c.addView(body("turning this on does not ask for su by itself. test root, or any root button you tap after that, is what asks.",col));
  c.addView(rootToggle("enable root extras","unlocks the root buttons on this tab","rootEnabled",false,col,on->{
   if(!on){
    Prefs.sp(this).edit().putBoolean("rootWatcher",false).apply();
    RootWatcherService.stop(this);
    rootMessage="root extras off. watcher stopped too.";
   }else{
    rootMessage="root extras on. tap test root when you are ready — that is the first su ask.";
   }
   build();
  }));
  c.addView(rootToggle("show root tab","hide it here or in settings > advanced","showRootTab",false,col,on->{
   if(!on)tab="Home";
   build();
  }));
  String cached=safeString("rootStatusText","not checked yet");
  long testedAt=safeLong("rootTestedAt",0);
  c.addView(body("last check: "+cached+(testedAt>0?"\nchecked "+new java.util.Date(testedAt):""),col));
  c.addView(body("android "+Build.VERSION.RELEASE+" (api "+Build.VERSION.SDK_INT+") • build "+Build.DISPLAY
   +"\nsleekboard is a "+(isSystemApp()?"system app":"normal user app")
   +" • direct boot: not claimed, settings need first unlock",col));
  java.util.List<ImeItem> items=listImesCached();
  String current=null;
  try{current=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);}catch(Throwable ignored){}
  StringBuilder enabled=new StringBuilder();
  for(ImeItem item:items)if(item.enabled){
   if(enabled.length()>0)enabled.append(", ");
   enabled.append(item.label);
  }
  c.addView(body("default keyboard: "+imeLabel(items,current)
   +"\nenabled keyboards: "+(enabled.length()==0?"none found":enabled.toString()),col));
  c.addView(primary(rootBusy?"working…":"test root",col,v->{
   if(rootBusy){toast("one root thing at a time");return;}
   runRootAsync("test root",RootTools.cmdRootStatus(),20,result->{
    RootTools.RootStatus st=RootTools.parseRootStatus(result.output);
    String summary;
    if(result.ok&&st.rootOk){
     Prefs.sp(this).edit().putBoolean("rootEnabled",true).apply();
     summary="root works. manager: "+st.manager
      +(st.managerVersion.isEmpty()?"":" "+st.managerVersion)
      +", selinux: "+st.selinux
      +(st.moduleCount>=0?", modules: "+st.moduleCount:"");
     rootMessage=summary;
    }else{
     summary="root did not answer as uid 0: "+(result.error.isEmpty()?"no root access granted":result.error);
     rootMessage=summary+" nothing else was changed.";
    }
    Prefs.sp(this).edit()
     .putString("rootStatusText",summary)
     .putString("rootManager",st.manager)
     .putString("rootManagerVersion",st.managerVersion)
     .putString("rootSelinux",st.selinux)
     .putBoolean("rootOk",result.ok&&st.rootOk)
     .putLong("rootTestedAt",System.currentTimeMillis()).apply();
   });
  }));
  c.addView(body("magisk is hidden/renamed on your phone, so the manager name may say not detected even when root works. uid 0 is the real test.",col));
  root.addView(c);
 }
 String imeLabel(java.util.List<ImeItem> items,String component){
  if(component==null||component.isEmpty())return "not set";
  for(ImeItem item:items)if(item.component.equals(component))return item.label+" ("+item.pkg+")";
  return component;
 }
 void keyboardManagerCard(int[] col){
  LinearLayout c=card(col);
  c.addView(eyebrow("keyboard manager",col));
  c.addView(h2("installed keyboards",col));
  java.util.List<ImeItem> items=listImesCached();
  if(items.isEmpty()){
   c.addView(body("android did not list any keyboards. that is weird — try system keyboard settings below.",col));
  }else{
   ImeItem selected=selectedImeItem(items);
   String[] labels=new String[items.size()];
   int selectedIndex=0;
   for(int i=0;i<items.size();i++){
    ImeItem item=items.get(i);
    labels[i]=item.label+(item.current?" — default":item.enabled?" — enabled":item.packageDisabled?" — package disabled":" — off");
    if(selected!=null&&item.component.equals(selected.component))selectedIndex=i;
   }
   c.addView(dropdown("rootImePick","selected keyboard",labels,selectedIndex,col,i->{
    selectedIme=items.get(i).component;build();
   }));
   for(ImeItem item:items){
    LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);
    row.setPadding(dp(10),dp(8),dp(10),dp(8));
    row.setBackground(glass(item.component.equals(selectedIme)?col[2]:0x22000000,0x22FFFFFF,14));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);row.setLayoutParams(lp);
    row.addView(text((item.current?"★ ":"")+item.label,14,col[3],true));
    row.addView(text(item.pkg+" • "+(item.packageDisabled?"package disabled":item.current?"default":item.enabled?"enabled":"not enabled"),11,col[4],false));
    row.setOnClickListener(v->{selectedIme=item.component;build();});
    c.addView(row);
   }
  }
  c.addView(buttonPair(col,"make sleekboard default",v->{
   if(!rootGate())return;
   String own=ownImeComponent();
   runRootAsync("make sleekboard default",RootTools.cmdImeSet(own),20,null);
  },"enable sleekboard",v->{
   if(!rootGate())return;
   runRootAsync("enable sleekboard",RootTools.cmdImeEnable(ownImeComponent()),20,null);
  }));
  c.addView(buttonPair(col,"switch to selected",v->{
   if(!rootGate())return;
   ImeItem item=selectedImeItem(listImes());
   if(item==null){toast("no keyboard selected");return;}
   if(item.packageDisabled){rootMessage=item.label+" is package-disabled. enable its package first below.";build();return;}
   runRootAsync("switch to "+item.label,RootTools.cmdImeSet(item.component),20,null);
  },"system picker",v->{
   try{
    InputMethodManager imm=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
    if(imm!=null)imm.showInputMethodPicker();
    else toast("picker unavailable");
   }catch(Throwable e){toast("picker unavailable: "+RootTools.plainError(e));}
  }));
  c.addView(secondary("open system keyboard settings",col,v->{
   try{startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));}
   catch(Throwable e){
    try{startActivity(new Intent(Settings.ACTION_SETTINGS));}
    catch(Throwable e2){toast("settings would not open");}
   }
  }));
  c.addView(body("restart tools act on the selected keyboard. clear cache only clears cache — never its data, dictionary or settings.",col));
  c.addView(buttonPair(col,"force-stop selected",v->{
   ImeItem item=selectedImeItem(listImes());
   if(item==null){toast("no keyboard selected");return;}
   if(item.pkg.equals(getPackageName())){
    rootMessage="not force-stopping sleekboard from inside sleekboard. switch keyboards and back instead.";
    build();return;
   }
   confirm("force-stop "+item.label+"?",
    "this closes that keyboard app. android can start it again when needed. no data is deleted.",
    "force-stop",()->{
     if(rootGate())runRootAsync("force-stop "+item.label,RootTools.cmdForceStop(item.pkg),20,null);
    });
  },"clear cache only",v->{
   ImeItem item=selectedImeItem(listImes());
   if(item==null){toast("no keyboard selected");return;}
   confirm("clear "+item.label+" cache?",
    "cache only. its data, dictionary and settings stay put.",
    "clear cache",()->{
     if(rootGate())runRootAsync("clear cache for "+item.label,RootTools.cmdClearCache(item.pkg),20,null);
    });
  }));
  c.addView(buttonPair(col,"disable selected package",v->disableSelectedImePackage(),
   "enable selected package",v->{
    ImeItem item=selectedImeItem(listImes());
    if(item==null){toast("no keyboard selected");return;}
    confirm("enable "+item.label+" package?",
     "this re-enables "+item.pkg+". you may still need to enable it as a keyboard after.",
     "enable package",()->{
      if(!rootGate())return;
      runRootAsync("enable package "+item.pkg,RootTools.cmdPackageEnabled(item.pkg,true),20,result->{
       if(result.ok)rememberDisabledIme(item.pkg,false);
       rootMessage=result.ok?item.label+" package enabled.":item.label+" package did not enable: "+result.error;
      });
     });
   }));
  String disabledByUs=safeString("rootDisabledImePackages","");
  if(disabledByUs!=null&&!disabledByUs.trim().isEmpty()){
   c.addView(body("packages sleekboard disabled for you: "+disabledByUs.replace("\n",", ")
    +"\nselect one above and tap enable selected package to undo.",col));
  }
  root.addView(c);
 }
 void rememberDisabledIme(String pkg,boolean disabled){
  java.util.LinkedHashSet<String> set=new java.util.LinkedHashSet<>();
  String raw=safeString("rootDisabledImePackages","");
  if(raw!=null)for(String line:raw.split("\\R"))if(RootTools.validPackage(line.trim()))set.add(line.trim());
  if(disabled)set.add(pkg);else set.remove(pkg);
  Prefs.sp(this).edit().putString("rootDisabledImePackages",String.join("\n",set)).apply();
 }
 void disableSelectedImePackage(){
  java.util.List<ImeItem> items=listImes();
  ImeItem item=selectedImeItem(items);
  if(item==null){toast("no keyboard selected");return;}
  if(item.pkg.equals(getPackageName())){
   rootMessage="nope — sleekboard will not disable itself.";
   build();return;
  }
  int enabledCount=0;boolean sleekEnabled=false;
  for(ImeItem other:items){
   if(other.enabled&&!other.packageDisabled)enabledCount++;
   if(other.pkg.equals(getPackageName())&&other.enabled&&!other.packageDisabled)sleekEnabled=true;
  }
  if(item.enabled&&enabledCount<=1){
   rootMessage="not disabling the only enabled keyboard. enable sleekboard or another keyboard first.";
   build();return;
  }
  if(item.current&&!sleekEnabled){
   rootMessage="that is your default keyboard and sleekboard is not enabled yet. enable sleekboard first so you are never keyboard-less.";
   build();return;
  }
  confirm("disable "+item.label+" package?",
   "strong move: android will treat "+item.pkg+" as disabled until you re-enable it here or in system settings. "
   +(item.current?"sleekboard will become default first. ":"")
   +"no app data is deleted.",
   "disable package",()->{
    if(!rootGate())return;
    String command=item.current
     ?RootTools.cmdImeSet(ownImeComponent())+" && "+RootTools.cmdPackageEnabled(item.pkg,false)
     :RootTools.cmdPackageEnabled(item.pkg,false);
    runRootAsync("disable package "+item.pkg,command,20,result->{
     if(result.ok)rememberDisabledIme(item.pkg,true);
     rootMessage=result.ok
      ?item.label+" package disabled. undo is enable selected package above."
      :item.label+" package did not disable: "+result.error;
    });
   });
 }
 boolean hasUsageAccess(){
  try{
   AppOpsManager ops=(AppOpsManager)getSystemService(APP_OPS_SERVICE);
   if(ops==null)return false;
   int mode=ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
    android.os.Process.myUid(),getPackageName());
   return mode==AppOpsManager.MODE_ALLOWED;
  }catch(Throwable e){return false;}
 }
 void perAppRulesCard(int[] col){
  LinearLayout c=card(col);
  c.addView(eyebrow("per-app keyboards",col));
  c.addView(h2("rules",col));
  c.addView(body("foreground app comes from usage access, never su polling. root only runs when the app changes and the rule keyboard is different. watcher is off unless you turn it on.",col));
  java.util.List<ImeItem> items=listImesCached();
  ImeItem selected=selectedImeItem(items);
  c.addView(body("selected keyboard for new rules: "+(selected==null?"none":selected.label+" ("+selected.pkg+")")
   +"\nchange it in keyboard manager above.",col));
  EditText pkgInput=new EditText(this);
  pkgInput.setHint("app package, like com.example.app");
  pkgInput.setText(rulePackageDraft);
  pkgInput.setTextColor(col[3]);pkgInput.setHintTextColor(col[4]);pkgInput.setTextSize(14);
  pkgInput.setSingleLine(true);
  pkgInput.setBackground(glass(0x33000000,0x33FFFFFF,14));
  pkgInput.setPadding(dp(12),dp(10),dp(12),dp(10));
  c.addView(pkgInput);
  c.addView(primary("save rule for selected keyboard",col,v->{
   String pkg=pkgInput.getText().toString().trim();
   rulePackageDraft=pkg;
   if(!RootTools.validPackage(pkg)){toast("that package name does not look right");return;}
   ImeItem item=selectedImeItem(listImes());
   if(item==null){toast("pick a keyboard first");return;}
   try{getPackageManager().getApplicationInfo(pkg,0);}
   catch(Throwable e){toast("that app is not installed");return;}
   java.util.List<RootTools.Rule> rules=RootTools.parseRules(safeString("rootRules",""));
   boolean replaced=false;
   for(RootTools.Rule rule:rules)if(rule.appPackage.equals(pkg)){rule.imeComponent=item.component;replaced=true;}
   if(!replaced)rules.add(new RootTools.Rule(pkg,item.component));
   Prefs.sp(this).edit().putString("rootRules",RootTools.encodeRules(rules)).apply();
   rulePackageDraft="";
   rootMessage="rule saved: "+pkg+" → "+item.label;
   build();
  }));
  String fallback=safeString("rootFallbackIme","");
  String[] fallbackLabels=new String[items.size()+1];
  fallbackLabels[0]="leave keyboard alone";
  int fallbackIndex=0;
  for(int i=0;i<items.size();i++){
   fallbackLabels[i+1]=items.get(i).label;
   if(items.get(i).component.equals(fallback))fallbackIndex=i+1;
  }
  c.addView(dropdown("rootFallback","fallback for apps with no rule",fallbackLabels,fallbackIndex,col,i->{
   Prefs.sp(this).edit().putString("rootFallbackIme",i==0?"":items.get(i-1).component).apply();
   build();
  }));
  java.util.List<RootTools.Rule> rules=RootTools.parseRules(safeString("rootRules",""));
  if(rules.isEmpty()){
   c.addView(body("no rules yet. add one above, then either apply it manually or turn the watcher on.",col));
  }else{
   for(RootTools.Rule rule:rules){
    LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);
    row.setPadding(dp(10),dp(8),dp(10),dp(8));
    row.setBackground(glass(0x22000000,0x22FFFFFF,14));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);row.setLayoutParams(lp);
    row.addView(text(rule.appPackage,13,col[3],true));
    row.addView(text("→ "+imeLabel(items,rule.imeComponent),12,col[4],false));
    LinearLayout buttons=new LinearLayout(this);buttons.setOrientation(LinearLayout.HORIZONTAL);
    Button apply=secondary("apply now",col,v->{
     if(rootGate())runRootAsync("apply rule for "+rule.appPackage,
      RootTools.cmdImeSet(rule.imeComponent),20,null);
    });
    Button edit=secondary("edit",col,v->{
     rulePackageDraft=rule.appPackage;selectedIme=rule.imeComponent;build();
    });
    Button delete=secondary("delete",col,v->confirm("delete this rule?",
     rule.appPackage+" will use the fallback instead.","delete",()->{
      java.util.List<RootTools.Rule> next=RootTools.parseRules(safeString("rootRules",""));
      next.removeIf(r->r.appPackage.equals(rule.appPackage));
      Prefs.sp(this).edit().putString("rootRules",RootTools.encodeRules(next)).apply();
      rootMessage="rule deleted for "+rule.appPackage;
      build();
     }));
    for(Button b:new Button[]{apply,edit,delete}){
     LinearLayout.LayoutParams blp=new LinearLayout.LayoutParams(0,-2,1);
     blp.topMargin=dp(6);blp.leftMargin=dp(2);blp.rightMargin=dp(2);b.setLayoutParams(blp);
     buttons.addView(b);
    }
    row.addView(buttons);
    c.addView(row);
   }
  }
  boolean usage=hasUsageAccess();
  c.addView(body("usage access: "+(usage?"allowed":"not allowed yet")
   +"\nwatcher status: "+safeString("rootWatcherStatus","off"),col));
  c.addView(secondary("open usage access settings",col,v->{
   try{startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}
   catch(Throwable e){toast("usage settings would not open");}
  }));
  c.addView(rootToggle("per-app watcher","foreground service with a stop notification; root only on real app changes","rootWatcher",false,col,on->{
   if(on){
    if(!Prefs.b(this,"rootEnabled",false)){
     Prefs.sp(this).edit().putBoolean("rootWatcher",false).apply();
     rootMessage="turn root extras on before the watcher.";
    }else if(!hasUsageAccess()){
     Prefs.sp(this).edit().putBoolean("rootWatcher",false).apply();
     rootMessage="usage access first — sleekboard cannot see the foreground app without it.";
     try{startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}catch(Throwable ignored){}
    }else if(RootTools.parseRules(safeString("rootRules","")).isEmpty()
      &&safeString("rootFallbackIme","").isEmpty()){
     Prefs.sp(this).edit().putBoolean("rootWatcher",false).apply();
     rootMessage="add a rule or pick a fallback first, otherwise the watcher has nothing to do.";
    }else{
     if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
      requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},4107);
     }
     try{
      RootWatcherService.start(this);
      rootMessage="watcher on. it has a stop button in its notification.";
     }catch(Throwable e){
      Prefs.sp(this).edit().putBoolean("rootWatcher",false).apply();
      rootMessage="watcher would not start: "+RootTools.plainError(e);
     }
    }
   }else{
    RootWatcherService.stop(this);
    rootMessage="watcher off.";
   }
   build();
  }));
  c.addView(rootToggle("start watcher on boot","only works while root extras and the watcher are both on","rootBoot",false,col,on->{
   if(on&&!Prefs.b(this,"rootWatcher",false)){
    Prefs.sp(this).edit().putBoolean("rootBoot",false).apply();
    rootMessage="turn the watcher on first, then start-on-boot can stick.";
   }else{
    rootMessage=on?"watcher will start after boot.":"watcher will not start after boot.";
   }
   build();
  }));
  root.addView(c);
 }
 void customThemesCard(int[] col){
  java.util.List<RootTools.ThemeCandidate> themes=Prefs.customThemes(this);
  if(themes.isEmpty())return;
  LinearLayout c=card(col);
  c.addView(eyebrow("imported themes",col));
  c.addView(h2(themes.size()+" saved in sleekboard",col));
  for(int i=0;i<themes.size();i++){
   final int index=i;
   RootTools.ThemeCandidate theme=themes.get(i);
   boolean active=Prefs.customThemeActive(this)&&Prefs.i(this,"customThemeIndex",-1)==i;
   LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);
   row.setPadding(dp(10),dp(8),dp(10),dp(8));
   row.setBackground(glass(active?col[2]:0x22000000,0x22FFFFFF,14));
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);row.setLayoutParams(lp);
   row.addView(text((active?"★ ":"")+theme.name,14,col[3],true));
   LinearLayout swatches=new LinearLayout(this);swatches.setOrientation(LinearLayout.HORIZONTAL);
   for(int color:Prefs.colorsForCustom(this,theme.colors)){
    View swatch=new View(this);
    LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(dp(34),dp(18));
    slp.rightMargin=dp(4);swatch.setLayoutParams(slp);
    swatch.setBackground(glass(color,0x44FFFFFF,8));
    swatches.addView(swatch);
   }
   row.addView(swatches);
   row.addView(buttonPair(col,active?"wearing it":"apply",v->{
    if(rootBusy){toast("wait for the root thing to finish");return;}
    Prefs.sp(this).edit().putBoolean("customThemeActive",true).putInt("customThemeIndex",index).apply();
    toast(theme.name+" loaded");build();
   },"delete",v->{if(rootBusy){toast("wait for the root thing to finish");return;}confirm("delete "+theme.name+"?",
    "only the sleekboard copy goes away. the original theme file is untouched.","delete",()->{
     java.util.List<RootTools.ThemeCandidate> next=Prefs.customThemes(this);
     if(index<next.size())next.remove(index);
     int activeIndex=Prefs.i(this,"customThemeIndex",-1);
     boolean stillActive=Prefs.b(this,"customThemeActive",false)&&activeIndex!=index;
     if(activeIndex>index)activeIndex--;
     Prefs.sp(this).edit()
      .putString("customThemes",RootTools.encodeCustomThemes(next))
      .putBoolean("customThemeActive",stillActive&&activeIndex>=0&&activeIndex<next.size())
      .putInt("customThemeIndex",activeIndex).apply();
     rootMessage=theme.name+" deleted from sleekboard.";
     build();
    });}));
   c.addView(row);
  }
  root.addView(c);
 }
 int saveImportedTheme(RootTools.ThemeCandidate theme,boolean apply){
  java.util.List<RootTools.ThemeCandidate> themes=Prefs.customThemes(this);
  for(int i=0;i<themes.size();i++){
   if(themes.get(i).name.equals(theme.name)&&Arrays.equals(themes.get(i).colors,theme.colors)){
    if(apply)Prefs.sp(this).edit().putBoolean("customThemeActive",true).putInt("customThemeIndex",i).apply();
    return i;
   }
  }
  if(themes.size()>=200)return -1;
  themes.add(theme);
  int index=themes.size()-1;
  SharedPreferences.Editor editor=Prefs.sp(this).edit()
   .putString("customThemes",RootTools.encodeCustomThemes(themes));
  if(apply)editor.putBoolean("customThemeActive",true).putInt("customThemeIndex",index);
  editor.apply();
  return index;
 }
 void themeImportCard(int[] col){
  LinearLayout c=card(col);
  c.addView(eyebrow("rboard / gboard themes",col));
  c.addView(h2("import theme colors",col));
  c.addView(body("sleekboard reads theme css and converts the colors into its own theme. images and gradients are not copied, and nothing third-party gets baked into the apk.",col));
  c.addView(buttonPair(col,"scan with root",v->{
   if(!rootGate())return;
   runRootAsync("scan for gboard themes",RootTools.cmdThemeScan(),25,result->{
    java.util.LinkedHashSet<String> paths=new java.util.LinkedHashSet<>();
    if(result.output!=null)for(String line:result.output.split("\\R")){
     String path=line.trim();
     if(RootTools.validThemePath(path))paths.add(path);
    }
    Prefs.sp(this).edit().putString("rootThemeScanCache",String.join("\n",paths)).apply();
    rootMessage=result.ok
     ?"theme scan done: "+paths.size()+" theme zip"+(paths.size()==1?"":"s")+" found."
     :"theme scan did not finish: "+result.error;
   });
  },"pick theme zip / pack",v->pickFile(REQ_THEME_FILE,
   new String[]{"application/zip","application/octet-stream","*/*"})));
  String cache=safeString("rootThemeScanCache","");
  java.util.List<String> paths=new ArrayList<>();
  if(cache!=null)for(String line:cache.split("\\R"))if(RootTools.validThemePath(line.trim()))paths.add(line.trim());
  if(!paths.isEmpty()){
   c.addView(body(paths.size()+" scanned theme file"+(paths.size()==1?"":"s")
    +(paths.size()>60?". showing first 60; import all handles up to 50.":""),col));
   c.addView(body("import all copies each file with root. if magisk asks every time, grant sleekboard in magisk first or import one by one.",col));
   c.addView(secondary("import all parseable (up to 50)",col,v->importAllScannedThemes(paths)));
   int shown=Math.min(60,paths.size());
   for(int i=0;i<shown;i++){
    final String path=paths.get(i);
    LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);
    row.setPadding(dp(10),dp(8),dp(10),dp(8));
    row.setBackground(glass(0x22000000,0x22FFFFFF,14));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);row.setLayoutParams(lp);
    row.addView(text(path.substring(path.lastIndexOf('/')+1),13,col[3],true));
    row.addView(text(path,10,col[4],false));
    row.addView(secondary("import this one",col,v->importScannedTheme(path)));
    c.addView(row);
   }
  }
  if(!pendingThemes.isEmpty()){
   c.addView(h2("ready to save",col));
   for(RootTools.ThemeCandidate theme:pendingThemes){
    LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);
    row.setPadding(dp(10),dp(8),dp(10),dp(8));
    row.setBackground(glass(col[2],0x33FFFFFF,14));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);row.setLayoutParams(lp);
    row.addView(text(theme.name,14,col[3],true));
    row.addView(text(theme.source+" • "+theme.note,11,col[4],false));
    LinearLayout swatches=new LinearLayout(this);swatches.setOrientation(LinearLayout.HORIZONTAL);
    for(int color:theme.colors){
     View swatch=new View(this);
     LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(dp(34),dp(18));
     slp.rightMargin=dp(4);swatch.setLayoutParams(slp);
     swatch.setBackground(glass(color,0x44FFFFFF,8));
     swatches.addView(swatch);
    }
    row.addView(swatches);
    row.addView(buttonPair(col,"save",v->{
     int index=saveImportedTheme(theme,false);
     rootMessage=index>=0?theme.name+" saved. find it under imported themes.":"theme shelf is full at 200.";
     pendingThemes.remove(theme);build();
    },"save + apply",v->{
     int index=saveImportedTheme(theme,true);
     rootMessage=index>=0?theme.name+" saved and loaded.":"theme shelf is full at 200.";
     pendingThemes.remove(theme);build();
    }));
    c.addView(row);
   }
   c.addView(buttonPair(col,"save all",v->{
    int saved=0;
    for(RootTools.ThemeCandidate theme:new ArrayList<>(pendingThemes))
     if(saveImportedTheme(theme,false)>=0)saved++;
    pendingThemes.clear();
    rootMessage=saved+" imported theme"+(saved==1?"":"s")+" saved.";
    build();
   },"discard",v->{pendingThemes.clear();rootMessage="imported theme preview discarded.";build();}));
  }
  root.addView(c);
  customThemesCard(col);
 }
 void importScannedTheme(String path){
  if(!rootGate())return;
  java.io.File cacheFile=new java.io.File(getCacheDir(),"root-theme.zip");
  String command;
  try{command=RootTools.cmdCopyThemeToCache(path,cacheFile.getAbsolutePath());}
  catch(Throwable e){rootMessage="that theme path failed validation, so sleekboard refused it.";build();return;}
  runRootAsync("import theme "+path.substring(path.lastIndexOf('/')+1),command,25,result->{
   if(!result.ok){
    rootMessage="could not copy that theme out: "+result.error;
    return;
   }
   try(java.io.FileInputStream in=new java.io.FileInputStream(cacheFile)){
    RootTools.ThemeParseResult parsed=RootTools.parseThemeZip(in,path);
    pendingThemes.clear();pendingThemes.addAll(parsed.themes);
    rootMessage=parsed.themes.isEmpty()
     ?"that theme could not be converted: "+String.join("; ",parsed.unsupported)
     :parsed.themes.size()+" theme ready below. preview it, then save or save + apply.";
   }catch(Throwable e){
    rootMessage="theme import failed: "+RootTools.plainError(e);
   }finally{
    //noinspection ResultOfMethodCallIgnored
    cacheFile.delete();
   }
  });
 }
 void importAllScannedThemes(java.util.List<String> paths){
  if(!rootGate())return;
  if(paths.isEmpty()){toast("scan first");return;}
  rootBusy=true;rootMessage="importing scanned themes…";build();
  new Thread(()->{
   int imported=0,unsupported=0,checked=0;
   String lastError="";
   java.io.File cacheFile=new java.io.File(getCacheDir(),"root-theme.zip");
   for(String path:paths){
    if(checked>=50)break;
    checked++;
    try{
     RootTools.Result copied=RootTools.runRoot(
      RootTools.cmdCopyThemeToCache(path,cacheFile.getAbsolutePath()),25);
     if(!copied.ok){unsupported++;lastError=copied.error;continue;}
     try(java.io.FileInputStream in=new java.io.FileInputStream(cacheFile)){
      RootTools.ThemeParseResult parsed=RootTools.parseThemeZip(in,path);
      if(parsed.themes.isEmpty())unsupported++;
      for(RootTools.ThemeCandidate theme:parsed.themes){
       // Save on the UI thread would be nicer, but prefs writes are
       // thread-safe and this keeps one busy state for the whole batch.
       if(saveImportedTheme(theme,false)>=0)imported++;
       else unsupported++;
      }
     }
    }catch(Throwable e){
     unsupported++;lastError=RootTools.plainError(e);
    }finally{
     //noinspection ResultOfMethodCallIgnored
     cacheFile.delete();
    }
   }
   final int finalImported=imported,finalUnsupported=unsupported,finalChecked=checked;
   final String finalError=lastError;
   new Handler(Looper.getMainLooper()).post(()->{
    rootBusy=false;
    String message="checked "+finalChecked+" theme files: "+finalImported+" saved, "
     +finalUnsupported+" unsupported or unreadable."
     +(finalError.isEmpty()?"":" last problem: "+finalError);
    logRoot("import all scanned themes",message);
    rootMessage=message;
    if(!isFinishing())build();
   });
  }).start();
 }
 void rootDictionaryCard(int[] col){
  LinearLayout c=card(col);
  c.addView(eyebrow("gboard dictionary",col));
  c.addView(h2("bring your words over",col));
  c.addView(body("only known personal-dictionary databases are read, only when you tap, and only after you confirm. learned typing history and clipboard databases are not touched. words stay on your phone.",col));
  c.addView(buttonPair(col,"import with root",v->confirm("read gboard personal dictionary?",
   "sleekboard will copy the known personal-dictionary database into its own cache, read word/shortcut entries, show you a preview, then delete the copy. nothing is imported until you tap import on the preview.",
   "read it",this::importDictionaryWithRoot),
   "pick dictionary file",v->pickFile(REQ_DICT_FILE,
    new String[]{"application/zip","text/plain","application/octet-stream","*/*"})));
  c.addView(body("file picker accepts gboard PersonalDictionary.zip or dictionary.txt. clipboard import is intentionally not here: gboard clipboard data can hold sensitive clips, and there is no clean way to import it without showing or logging stuff that should stay private.",col));
  if(!pendingDict.isEmpty()){
   c.addView(h2(pendingDict.size()+" entries ready",col));
   c.addView(body("from "+pendingDictSource+". preview:",col));
   StringBuilder preview=new StringBuilder();
   int shown=Math.min(12,pendingDict.size());
   for(int i=0;i<shown;i++){
    RootTools.DictEntry entry=pendingDict.get(i);
    if(preview.length()>0)preview.append("\n");
    preview.append(entry.shortcut.isEmpty()?"• ":"• "+entry.shortcut+" → ").append(entry.word);
   }
   if(pendingDict.size()>shown)preview.append("\n…and ").append(pendingDict.size()-shown).append(" more");
   c.addView(body(preview.toString(),col));
   c.addView(buttonPair(col,"import + merge",v->{
    RootTools.DictMergeResult merged=RootTools.mergeDictionary(
     Prefs.sp(this).getString("userDict",""),
     Prefs.sp(this).getString("snippets",""),
     pendingDict);
    Prefs.sp(this).edit()
     .putString("userDict",merged.userDict)
     .putString("snippets",merged.snippets).apply();
    rootMessage="dictionary merged: "+merged.addedWords+" words added, "
     +merged.skippedWords+" already there or unusable, "
     +merged.addedShortcuts+" shortcuts added, "
     +merged.skippedShortcuts+" shortcuts skipped.";
    logRoot("dictionary import","added "+merged.addedWords+" words, "+merged.addedShortcuts+" shortcuts");
    pendingDict.clear();pendingDictSource="";
    build();
   },"discard",v->{
    pendingDict.clear();pendingDictSource="";
    rootMessage="dictionary preview discarded. nothing was imported.";
    build();
   }));
  }
  root.addView(c);
 }
 void importDictionaryWithRoot(){
  if(!rootGate())return;
  rootBusy=true;rootMessage="reading personal dictionary…";build();
  new Thread(()->{
   java.util.List<RootTools.DictEntry> entries=new ArrayList<>();
   java.util.List<String> notes=new ArrayList<>();
   try{
    RootTools.Result presence=RootTools.runRoot(RootTools.cmdDictionaryDbPresence(),20);
    if(!presence.ok)throw new Exception(presence.error);
    for(int i=0;i<RootTools.DICTIONARY_DB_PATHS.length;i++){
     if(!presence.output.contains(i+"=1")){
      notes.add("source "+(i+1)+" not present");
      continue;
     }
     java.io.File cacheFile=new java.io.File(getCacheDir(),"root-dictionary-"+i+".db");
     try{
      RootTools.Result copied=RootTools.runRoot(
       RootTools.cmdCopyDictionaryDb(i,cacheFile.getAbsolutePath()),20);
      if(!copied.ok){notes.add("source "+(i+1)+" could not be copied: "+copied.error);continue;}
      java.util.List<RootTools.DictEntry> found=readDictionaryDatabase(cacheFile);
      if(found.isEmpty())notes.add("source "+(i+1)+" had no readable word/shortcut table");
      entries.addAll(found);
     }finally{
      //noinspection ResultOfMethodCallIgnored
      cacheFile.delete();
      //noinspection ResultOfMethodCallIgnored
      new java.io.File(cacheFile.getAbsolutePath()+"-journal").delete();
      //noinspection ResultOfMethodCallIgnored
      new java.io.File(cacheFile.getAbsolutePath()+"-wal").delete();
      //noinspection ResultOfMethodCallIgnored
      new java.io.File(cacheFile.getAbsolutePath()+"-shm").delete();
     }
    }
   }catch(Throwable e){
    notes.add(RootTools.plainError(e));
   }
   new Handler(Looper.getMainLooper()).post(()->{
    rootBusy=false;
    pendingDict.clear();pendingDict.addAll(entries);
    pendingDictSource="gboard / android personal dictionary";
    String message=entries.isEmpty()
     ?"no dictionary entries could be read. "+String.join("; ",notes)
      +". use pick dictionary file with gboard's exported PersonalDictionary.zip instead."
     :entries.size()+" dictionary entries ready to preview below. nothing imported yet.";
    logRoot("read gboard dictionary",entries.size()+" entries found");
    rootMessage=message;
    if(!isFinishing())build();
   });
  }).start();
 }
 java.util.List<RootTools.DictEntry> readDictionaryDatabase(java.io.File file){
  java.util.List<RootTools.DictEntry> out=new ArrayList<>();
  SQLiteDatabase db=null;
  try{
   db=SQLiteDatabase.openDatabase(file.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY);
   java.util.List<String> tables=new ArrayList<>();
   try(Cursor cursor=db.rawQuery(
    "SELECT name FROM sqlite_master WHERE type='table'",null)){
    while(cursor.moveToNext()){
     String table=cursor.getString(0);
     if(table==null)continue;
     String lower=table.toLowerCase(java.util.Locale.US);
     if(lower.contains("clip")||lower.contains("history")||lower.contains("training")
      ||lower.contains("sticker")||lower.contains("gif")||lower.startsWith("sqlite_")
      ||lower.equals("android_metadata"))continue;
     if(table.matches("[A-Za-z_][A-Za-z0-9_]{0,63}"))tables.add(table);
    }
   }
   for(String table:tables){
    java.util.List<String> columns=new ArrayList<>();
    try(Cursor cursor=db.rawQuery("PRAGMA table_info(\""+table+"\")",null)){
     while(cursor.moveToNext()){
      String column=cursor.getString(1);
      if(column!=null&&column.matches("[A-Za-z_][A-Za-z0-9_]{0,63}"))columns.add(column);
     }
    }
    String wordColumn=firstColumn(columns,"word","value","text","entry","phrase");
    String shortcutColumn=firstColumn(columns,"shortcut","key","abbreviation","abbr","trigger");
    if(wordColumn==null)continue;
    String sql="SELECT \""+wordColumn+"\""
     +(shortcutColumn==null?"":", \""+shortcutColumn+"\"")
     +" FROM \""+table+"\" LIMIT 10000";
    try(Cursor cursor=db.rawQuery(sql,null)){
     while(cursor.moveToNext()&&out.size()<10000){
      String word=cursor.isNull(0)?"":cursor.getString(0);
      String shortcut=shortcutColumn==null||cursor.isNull(1)?"":cursor.getString(1);
      if(word!=null&&!word.trim().isEmpty())
       out.add(new RootTools.DictEntry(word.trim(),shortcut==null?"":shortcut.trim()));
     }
    }catch(Throwable ignored){}
   }
  }catch(Throwable ignored){
  }finally{
   if(db!=null)try{db.close();}catch(Throwable ignored){}
  }
  return out;
 }
 String firstColumn(java.util.List<String> columns,String... wanted){
  for(String want:wanted)for(String column:columns)
   if(column.equalsIgnoreCase(want))return column;
  return null;
 }
 void modulesCard(int[] col){
  LinearLayout c=card(col);
  c.addView(eyebrow("root modules",col));
  c.addView(h2("emoji, font, sound and friends",col));
  c.addView(body("inventory reads module.prop files only. enable/disable uses the standard disable flag and needs a reboot. core hiding/root modules are blocked here — use your root manager for those.",col));
  c.addView(buttonPair(col,"refresh modules",v->{
   if(!rootGate())return;
   runRootAsync("refresh module list",RootTools.cmdModuleInventory(),25,result->{
    if(result.ok){
     Prefs.sp(this).edit().putString("rootModuleCache",result.output).apply();
     int count=RootTools.parseModuleInventory(result.output).size();
     rootMessage="module list refreshed: "+count+" module"+(count==1?"":"s")+".";
    }else rootMessage="module list did not refresh: "+result.error;
   });
  },"open root manager",v->openRootManager()));
  c.addView(rootToggle("only emoji/font/sound/keyboard modules","hide the rest of the inventory","rootModulesRelevantOnly",false,col,on->build()));
  java.util.List<RootTools.ModuleInfo> modules=RootTools.parseModuleInventory(
   safeString("rootModuleCache",""));
  boolean relevantOnly=Prefs.b(this,"rootModulesRelevantOnly",false);
  int shown=0;
  for(RootTools.ModuleInfo module:modules){
   if(relevantOnly&&!module.relevant)continue;
   shown++;
   LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);
   row.setPadding(dp(10),dp(8),dp(10),dp(8));
   row.setBackground(glass(module.relevant?col[2]:0x22000000,0x22FFFFFF,14));
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);row.setLayoutParams(lp);
   row.addView(text((module.relevant?"✦ ":"")+module.displayName(),14,col[3],true));
   row.addView(text(module.id+(module.version.isEmpty()?"":" • "+module.version)
    +" • "+(module.removePending?"marked for removal":module.disabled?"disabled":"enabled")
    +(module.critical?" • core/hiding module":""),11,col[4],false));
   if(!module.description.isEmpty())row.addView(text(module.description,11,col[4],false));
   if(module.removePending){
    row.addView(body("marked for removal on reboot. sleekboard will not touch it.",col));
   }else if(module.critical&&!module.disabled){
    row.addView(body("disabling this is blocked in sleekboard because it can break root/hiding. use your root manager if you really mean it.",col));
   }else{
    boolean enable=module.disabled;
    row.addView(secondary(enable?"enable module":"disable module",col,v->confirm(
     (enable?"enable ":"disable ")+module.displayName()+"?",
     "this "+(enable?"removes":"adds")+" the standard disable flag for "+module.id
      +". it takes effect after reboot. nothing is deleted.",
     enable?"enable":"disable",()->{
      if(!rootGate())return;
      String command=RootTools.cmdModuleEnabled(module.id,enable)
       +"; "+RootTools.cmdModuleInventory();
      runRootAsync((enable?"enable module ":"disable module ")+module.id,command,25,result->{
       if(result.ok)Prefs.sp(this).edit().putString("rootModuleCache",result.output).apply();
       rootMessage=result.ok
        ?module.displayName()+" will be "+(enable?"enabled":"disabled")+" after reboot."
        :module.displayName()+" did not change: "+result.error;
      });
     })));
   }
   c.addView(row);
  }
  if(modules.isEmpty())c.addView(body("no module inventory yet. tap refresh modules — that is the su ask.",col));
  else if(shown==0)c.addView(body("no emoji/font/sound/keyboard modules in the inventory. turn the filter off to see everything.",col));
  root.addView(c);
 }
 void openRootManager(){
  String[] packages={"com.topjohnwu.magisk","me.weishu.kernelsu","me.bmax.apatch"};
  for(String pkg:packages){
   try{
    Intent intent=getPackageManager().getLaunchIntentForPackage(pkg);
    if(intent!=null){startActivity(intent);return;}
   }catch(Throwable ignored){}
  }
  rootMessage="could not find a launchable magisk/kernelsu/apatch app. hidden magisk uses a random package name, so open it from your launcher.";
  build();
 }
 void systemAppCard(int[] col){
  LinearLayout c=card(col);
  c.addView(eyebrow("system app helper",col));
  c.addView(h2(isSystemApp()?"sleekboard is a system app":"make a system-app module",col));
  c.addView(body("this generates a magisk-style module zip containing the current sleekboard apk. sleekboard does not install it for you. you review it, install it in your root manager, reboot, and rollback is disabling/removing the module.",col));
  c.addView(body("direct boot honesty: sleekboard settings live in credential-encrypted storage, so even as a system app it may only appear after first unlock. the ime is not marked directBootAware because pretending otherwise could lose settings.",col));
  c.addView(primary("generate module zip",col,v->createFile(REQ_MODULE_ZIP,
   "application/zip","sleekboard-system-v"+appVersionName()+".zip")));
  root.addView(c);
 }
 void rootBackupCard(int[] col){
  LinearLayout c=card(col);
  c.addView(eyebrow("backup / restore",col));
  c.addView(h2("portable sleekboard file",col));
  c.addView(body("exports settings, dictionary, snippets, imported themes, spacebar/animation choices and per-app rules. clipboard history and root on/off state are deliberately left out, so importing can never surprise-enable root.",col));
  c.addView(buttonPair(col,"export backup",v->createFile(REQ_BACKUP_EXPORT,
    "application/json","sleekboard-backup-v"+appVersionName()+".json"),
   "import backup",v->pickFile(REQ_BACKUP_IMPORT,
    new String[]{"application/json","text/plain","application/octet-stream","*/*"})));
  c.addView(body("optional root data backup is a tar of sleekboard's own app data. that includes settings, dictionary, snippets and saved clips. keep it private. restore is manual on purpose — sleekboard will not overwrite its own data with root.",col));
  c.addView(secondary("root backup app data (.tar)",col,v->confirm("back up sleekboard app data with root?",
   "the tar will contain sleekboard settings, dictionary, snippets and saved clipboard history. only save it somewhere private.",
   "choose where",()->{
    if(rootGate())createFile(REQ_ROOT_DATA_BACKUP,"application/x-tar","sleekboard-root-data.tar");
   })));
  root.addView(c);
 }
 String rootDiagnostics(){
  java.util.List<ImeItem> items=listImesCached();
  String current=null;
  try{current=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);}catch(Throwable ignored){}
  StringBuilder enabled=new StringBuilder();
  for(ImeItem item:items)if(item.enabled){
   if(enabled.length()>0)enabled.append(", ");
   enabled.append(item.label);
  }
  int moduleCount=RootTools.parseModuleInventory(
   safeString("rootModuleCache","")).size();
  long lastAt=safeLong("rootLastAt",0);
  return "SleekBoard root report\n"
   +"Version: v"+appVersionName()+" (build "+appVersionCode()+"), package "+getPackageName()+"\n"
   +"Root extras: "+(Prefs.b(this,"rootEnabled",false)?"on":"off")+"\n"
   +"Last root check: "+safeString("rootStatusText","not checked yet")
   +" (uid 0 verified: "+(Prefs.sp(this).contains("rootOk")?(Prefs.b(this,"rootOk",false)?"yes":"no"):"not checked")+")\n"
   +"Root manager: "+safeString("rootManager","not detected")
   +" "+safeString("rootManagerVersion","")+"\n"
   +"SELinux: "+safeString("rootSelinux","unknown")+"\n"
   +"Android: "+Build.VERSION.RELEASE+" (api "+Build.VERSION.SDK_INT+"), build "+Build.DISPLAY+"\n"
   +"SleekBoard install: "+(isSystemApp()?"system app":"user app")+", direct boot not claimed\n"
   +"Default keyboard: "+imeLabel(items,current)+"\n"
   +"Enabled keyboards: "+(enabled.length()==0?"none found":enabled.toString())+"\n"
   +"Modules in last inventory: "+moduleCount+"\n"
   +"Per-app rules: "+RootTools.parseRules(safeString("rootRules","")).size()
   +", watcher: "+(Prefs.b(this,"rootWatcher",false)?"on":"off")
   +", start on boot: "+(Prefs.b(this,"rootBoot",false)?"on":"off")+"\n"
   +"Watcher status: "+safeString("rootWatcherStatus","off")+"\n"
   +"Last root action: "+safeString("rootLastAction","none")
   +" — "+safeString("rootLastResult","")
   +(lastAt>0?" ("+new java.util.Date(lastAt)+")":"")+"\n"
   +"Imported themes saved: "+Prefs.customThemes(this).size()+"\n"
   +"Internet: none. Imported dictionary/clipboard contents are never included in this report.";
 }
 void diagnosticsCard(int[] col){
  LinearLayout c=card(col);
  c.addView(eyebrow("diagnostics",col));
  c.addView(h2("plain-english root report",col));
  String report=rootDiagnostics();
  TextView reportView=text(report,11,col[4],false);
  reportView.setTypeface(Typeface.MONOSPACE);
  reportView.setTextIsSelectable(true);
  c.addView(reportView);
  c.addView(buttonPair(col,"copy report",v->{
   ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
   if(cm!=null)cm.setPrimaryClip(ClipData.newPlainText("sleekboard root report",report));
   toast("root report copied");
  },"refresh view",v->build()));
  root.addView(c);
 }
 void pickFile(int requestCode,String[] mimeTypes){
  try{
   Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
   intent.addCategory(Intent.CATEGORY_OPENABLE);
   intent.setType("*/*");
   intent.putExtra(Intent.EXTRA_MIME_TYPES,mimeTypes);
   startActivityForResult(intent,requestCode);
  }catch(Throwable e){toast("file picker would not open");}
 }
 void createFile(int requestCode,String mimeType,String title){
  try{
   Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
   intent.addCategory(Intent.CATEGORY_OPENABLE);
   intent.setType(mimeType);
   intent.putExtra(Intent.EXTRA_TITLE,title);
   startActivityForResult(intent,requestCode);
  }catch(Throwable e){toast("file picker would not open");}
 }
 @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
  super.onActivityResult(requestCode,resultCode,data);
  if(resultCode!=RESULT_OK||data==null||data.getData()==null)return;
  Uri uri=data.getData();
  if(requestCode==REQ_THEME_FILE)handleThemeFile(uri);
  else if(requestCode==REQ_DICT_FILE)handleDictionaryFile(uri);
  else if(requestCode==REQ_BACKUP_EXPORT)handleBackupExport(uri);
  else if(requestCode==REQ_BACKUP_IMPORT)handleBackupImport(uri);
  else if(requestCode==REQ_MODULE_ZIP)handleModuleZip(uri);
  else if(requestCode==REQ_ROOT_DATA_BACKUP)handleRootDataBackup(uri);
 }
 void handleThemeFile(Uri uri){
  rootBusy=true;rootMessage="reading theme file…";build();
  new Thread(()->{
   RootTools.ThemeParseResult parsed;
   try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
    if(in==null)throw new java.io.IOException("file picker gave no stream");
    parsed=RootTools.parseThemeZip(in,"picked theme file");
   }catch(Throwable e){
    parsed=new RootTools.ThemeParseResult();
    parsed.unsupported.add("picked theme file: "+RootTools.plainError(e));
   }
   final RootTools.ThemeParseResult finalParsed=parsed;
   new Handler(Looper.getMainLooper()).post(()->{
    rootBusy=false;
    pendingThemes.clear();pendingThemes.addAll(finalParsed.themes);
    rootMessage=finalParsed.themes.isEmpty()
     ?"that file could not be converted: "+String.join("; ",finalParsed.unsupported)
     :finalParsed.themes.size()+" theme ready below. preview it, then save or save + apply.";
    if(!isFinishing())build();
   });
  }).start();
 }
 void handleDictionaryFile(Uri uri){
  rootBusy=true;rootMessage="reading dictionary file…";build();
  new Thread(()->{
   java.util.List<RootTools.DictEntry> entries=new ArrayList<>();
   String error="";
   try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
    if(in==null)throw new java.io.IOException("file picker gave no stream");
    entries=RootTools.parseDictionaryZip(in);
   }catch(Throwable e){error=RootTools.plainError(e);}
   final java.util.List<RootTools.DictEntry> finalEntries=entries;
   final String finalError=error;
   new Handler(Looper.getMainLooper()).post(()->{
    rootBusy=false;
    pendingDict.clear();pendingDict.addAll(finalEntries);
    pendingDictSource="picked dictionary file";
    rootMessage=finalEntries.isEmpty()
     ?"no dictionary entries found in that file"+(finalError.isEmpty()?".":": "+finalError)
     :finalEntries.size()+" dictionary entries ready to preview below. nothing imported yet.";
    if(!isFinishing())build();
   });
  }).start();
 }
 void handleBackupExport(Uri uri){
  rootBusy=true;rootMessage="writing backup…";build();
  new Thread(()->{
   String message;
   try{
    String json=RootTools.encodeBackup(Prefs.sp(this).getAll());
    try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
     if(out==null)throw new java.io.IOException("file picker gave no stream");
     out.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    int count=RootTools.decodeBackup(json).size();
    message="backup exported: "+count+" settings saved. clipboard history and root on/off were left out on purpose.";
    logRoot("export backup",count+" settings");
   }catch(Throwable e){
    message="backup export failed: "+RootTools.plainError(e);
   }
   final String finalMessage=message;
   new Handler(Looper.getMainLooper()).post(()->{
    rootBusy=false;rootMessage=finalMessage;
    if(!isFinishing())build();
   });
  }).start();
 }
 void handleBackupImport(Uri uri){
  confirm("import sleekboard backup?",
   "settings, dictionary, snippets, imported themes and per-app rules in the file will replace the matching current ones. root extras, watcher and start-on-boot are never turned on by a backup.",
   "import",()->{
    rootBusy=true;rootMessage="reading backup…";build();
    new Thread(()->{
     String message;
     try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
      if(in==null)throw new java.io.IOException("file picker gave no stream");
      String json=new String(RootTools.readCapped(in,5*1024*1024),
       java.nio.charset.StandardCharsets.UTF_8);
      java.util.Map<String,Object> values=RootTools.decodeBackup(json);
      SharedPreferences.Editor editor=Prefs.sp(this).edit();
      for(java.util.Map.Entry<String,Object> entry:values.entrySet()){
       Object value=entry.getValue();
       if(value instanceof Boolean)editor.putBoolean(entry.getKey(),(Boolean)value);
       else if(value instanceof Integer)editor.putInt(entry.getKey(),(Integer)value);
       else if(value instanceof Long)editor.putLong(entry.getKey(),(Long)value);
       else if(value instanceof Float)editor.putFloat(entry.getKey(),(Float)value);
       else if(value instanceof String)editor.putString(entry.getKey(),(String)value);
       else if(value instanceof java.util.Set){
        java.util.Set<String> set=new java.util.LinkedHashSet<>();
        for(Object item:(java.util.Set<?>)value)if(item instanceof String)set.add((String)item);
        editor.putStringSet(entry.getKey(),set);
       }
      }
      editor.apply();
      message="backup imported: "+values.size()+" settings restored. root on/off was not changed by the file.";
      logRoot("import backup",values.size()+" settings");
     }catch(Throwable e){
      message="backup import failed: "+RootTools.plainError(e);
     }
     final String finalMessage=message;
     new Handler(Looper.getMainLooper()).post(()->{
      rootBusy=false;rootMessage=finalMessage;
      if(tab.equals("Root")&&!Prefs.b(this,"showRootTab",false))tab="Home";
      if(!isFinishing())build();
     });
    }).start();
   });
 }
 void handleModuleZip(Uri uri){
  rootBusy=true;rootMessage="building system-app module zip…";build();
  new Thread(()->{
   String message;
   try{
    String apkPath=getApplicationInfo().sourceDir;
    try(java.io.FileInputStream apk=new java.io.FileInputStream(apkPath);
        java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
     if(out==null)throw new java.io.IOException("file picker gave no stream");
     RootTools.writeSystemModuleZip(out,apk,appVersionName(),appVersionCode());
    }
    message="module zip written. sleekboard did not install it — review the readme inside, install in your root manager if you want it, then reboot.";
    logRoot("generate system module zip","written to picked file");
   }catch(Throwable e){
    message="module zip failed: "+RootTools.plainError(e);
   }
   final String finalMessage=message;
   new Handler(Looper.getMainLooper()).post(()->{
    rootBusy=false;rootMessage=finalMessage;
    if(!isFinishing())build();
   });
  }).start();
 }
 void handleRootDataBackup(Uri uri){
  if(!rootGate())return;
  rootBusy=true;rootMessage="backing up sleekboard app data with root…";build();
  new Thread(()->{
   java.io.File cacheFile=new java.io.File(getCacheDir(),"root-data-backup.tar");
   String message;
   try{
    RootTools.Result result=RootTools.runRoot(
     RootTools.cmdRootDataBackup(cacheFile.getAbsolutePath()),45);
    if(!result.ok)throw new Exception(result.error);
    try(java.io.FileInputStream in=new java.io.FileInputStream(cacheFile);
        java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
     if(out==null)throw new java.io.IOException("file picker gave no stream");
     byte[] buf=new byte[65536];int n;
     while((n=in.read(buf))>0)out.write(buf,0,n);
    }
    message="root app-data backup written. keep it private — it includes saved clips. restore stays manual.";
    logRoot("root app-data backup","written to picked file");
   }catch(Throwable e){
    message="root app-data backup failed: "+RootTools.plainError(e);
    logRoot("root app-data backup","failed: "+RootTools.plainError(e));
   }finally{
    //noinspection ResultOfMethodCallIgnored
    cacheFile.delete();
   }
   final String finalMessage=message;
   new Handler(Looper.getMainLooper()).post(()->{
    rootBusy=false;rootMessage=finalMessage;
    if(!isFinishing())build();
   });
  }).start();
 }

}
