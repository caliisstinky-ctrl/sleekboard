package com.sleekkeyboard.app;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
public class Prefs {
 private static SharedPreferences cachedSp=null;
 public static SharedPreferences sp(Context c){
  if(cachedSp==null)cachedSp=c.getApplicationContext()
   .getSharedPreferences("sleek_kb",Context.MODE_PRIVATE);
  return cachedSp;}
 private static Typeface poppinsReg=null;
 /** Poppins Regular is the default everywhere (Cali, Dec 30):
  *  the old Medium-for-emphasis path is retired; the boolean is kept
  *  only so existing call sites compile, and always yields Regular.
  *  ASCII-art labels stay monospace at their call sites (alignment). */
 public static Typeface typeface(Context c,boolean medium){
  try{
   if(poppinsReg==null)poppinsReg=Typeface.createFromAsset(c.getAssets(),"fonts/poppins_regular.ttf");
   return poppinsReg;
  }catch(Throwable e){return Typeface.DEFAULT;}
 }
 /** Parse the font once at IME/app start, never on first key draw. */
 public static void preloadTypeface(Context c){typeface(c,false);}
 public static boolean b(Context c,String k,boolean d){try{return sp(c).getBoolean(k,d);}catch(Throwable e){return d;}}
 public static int i(Context c,String k,int d){try{return sp(c).getInt(k,d);}catch(Throwable e){return d;}}
 public static int theme(Context c){int t=i(c,"theme",0);return t<0||t>=THEME_NAMES.length?0:t;}
 // Design preset (v0.20.0): Type Lab fresh, Classic on upgrade.
 // Written once on first read: an install with anything already
 // saved keeps its exact old look; a brand-new install (empty
 // prefs) starts on Cali's Type Lab pick. Nothing else is touched.
 public static int designPreset(Context c){
  try{
   SharedPreferences sp=sp(c);
   if(sp.contains("designPreset"))
    return DesignTools.clamp(sp.getInt("designPreset",DesignTools.TYPE_LAB));
   int d=DesignTools.defaultPreset(!sp.getAll().isEmpty());
   sp.edit().putInt("designPreset",d).apply();
   return d;
  }catch(Throwable e){return DesignTools.TYPE_LAB;}
 }
 public static int heightPct(Context c){return i(c,"height",86);}
 public static int keyText(Context c){return i(c,"keyText",94);}
 public static int gap(Context c){return i(c,"gap",3);}
 public static int bottom(Context c){return i(c,"bottom",4);}
 public static int corner(Context c){return i(c,"corner",10);}
 public static int glow(Context c){return i(c,"glow",30);}
 public static boolean vibrate(Context c){return b(c,"vibrate",true);}
 public static boolean suggestions(Context c){return b(c,"suggestions",true);}
 public static boolean numberRow(Context c){return b(c,"numberRow",false);}
 public static boolean glide(Context c){return b(c,"glide",true);}
 public static final String[] THEME_NAMES={"Sleek ★","All Black","Dark Dark Black","Black + Pink","AMOLED Pink","AMOLED Purple","Purple Glow","Rboard Borderless","Monet Wallpaper","Midnight Pink","Frosted AMOLED","SwiftBlack Pure","MD2 AMOLED Blue","MD2 AMOLED Red","MD2 AMOLED Green","TWRP Pink","MIUI Dark","Poco Dark","Veu Dark","Windows Dark","Xbox Green","iOS Dark","iOS Glass","iOS Light","Google Gradient Blue","Google Gradient Sunset","Swift Dark","Allo Blue","Ladybug","Hazy Summer","High Contrast","Glass Transparent","Ninja Pro","Razer Purple","Razer Teal","Razer Cyan","Razer Amber","Neon Nights","80s Arcade","Marshmallow Blue","Material Light","Material Dark","Catppuccin Mocha","Catppuccin Latte","Nord Frost","Dracula","Tokyo Night","Gruvbox Dark","Solarized Dark","Rose Pine","Animal Black","Ocean Deep","Forest AMOLED","Blood Moon","Gold AMOLED","Phantom Mint","Phantom Peach","Ultraviolet","Cyber Lime","Bubblegum Pop","Deep Space","Sakura Night","Matcha Dark","Coffee House","Arctic Glass","Sunset Strip","Lavender Milk","Charcoal Rose","Emerald City","Royal Amethyst","Candy Shop","Mono Ink","Paper Light","Denim Dark","Volcano","Phantom Violet"};
 public static final String[] THEME_CATS={"Glass","AMOLED","AMOLED","AMOLED","AMOLED","AMOLED","Neon","Material","Material","AMOLED","Glass","AMOLED","Material","Material","Material","Retro","Material","Material","Material","Retro","Retro","Glass","Glass","Light","Material","Material","Material","Material","Retro","Light","AMOLED","Glass","Glass","Neon","Neon","Neon","Neon","Neon","Retro","Light","Light","Material","Material","Light","Material","Neon","Material","Retro","Material","Material","AMOLED","Material","AMOLED","AMOLED","AMOLED","AMOLED","AMOLED","Neon","Neon","Light","Material","AMOLED","Material","Retro","Glass","Neon","Light","Material","AMOLED","AMOLED","Light","AMOLED","Light","Material","Retro","AMOLED"};
 static final int[][] THEMES={{0xFF000000,0xFF2A1B4D,0xFF3D2670,0xFFF5F0FF,0xFFB8ADD1,0xFFA86BFF},{0xFF000000,0xFF141414,0xFF262626,0xFFF5F5F5,0xFF9A9A9A,0xFFFFFFFF},{0xFF000000,0xFF0B0B0D,0xFF1E1E22,0xFFEDEDEF,0xFF8E8E96,0xFFB8B8C4},{0xFF000000,0xFF101010,0xFF2B1420,0xFFF7F7F7,0xFF9A9A9A,0xFFFF5CA8},{0xFF050002,0xFF1D0A14,0xFF38182A,0xFFFFE7F2,0xFFB98AA0,0xFFFF5CA8},{0xFF030108,0xFF140D26,0xFF2A1D4D,0xFFF1EBFF,0xFF9D92C4,0xFFA78BFA},{0xFF07030F,0xFF1D1438,0xFF38266B,0xFFF1EBFF,0xFF9D92C4,0xFFB79CFF},{0xFF0E0E12,0xFF1E1E26,0xFF343442,0xFFF2F2F7,0xFF9A9AA8,0xFF8AB4FF},{0xFF050505,0xFF15151A,0xFF2A2A33,0xFFF2F2F7,0xFF9A9AA5,0xFFA78BFA},{0xFF0D0208,0xFF240A1C,0xFF451433,0xFFFFE3F1,0xFFC48FAD,0xFFFF7EB6},{0xFF050507,0xFF1A1A20,0xFF2E2445,0xFFF2F2F7,0xFF9A9AA5,0xFFA78BFA},{0xFF000000,0xFF050505,0xFF191919,0xFFFFFFFF,0xFF777777,0xFFFFFFFF},{0xFF000000,0xFF101418,0xFF1E3A5F,0xFFE8F0FE,0xFF8A9BB0,0xFF8AB4FF},{0xFF000000,0xFF180C0C,0xFF4A1616,0xFFFFE8E8,0xFFB08A8A,0xFFFF6B6B},{0xFF000000,0xFF0C180E,0xFF164A24,0xFFE8FFE9,0xFF8AB096,0xFF5FD68A},{0xFF12060C,0xFF2A1020,0xFF4A1A38,0xFFFFE7F2,0xFFC49AB0,0xFFFF5CA8},{0xFF0A0A0C,0xFF1C1C22,0xFF2E2E38,0xFFF2F2F7,0xFF9A9AA8,0xFFFF7A45},{0xFF0A0A0A,0xFF1A1A1A,0xFF333333,0xFFFFFFFF,0xFF999999,0xFFFFD60A},{0xFF101014,0xFF1E1E26,0xFF34344A,0xFFF2F2F7,0xFF9A9AB0,0xFF7C6CFF},{0xFF0F0F0F,0xFF1F1F1F,0xFF333333,0xFFFFFFFF,0xFFAAAAAA,0xFF0078D4},{0xFF0A120A,0xFF162416,0xFF244A24,0xFFE8FFE8,0xFF8AB08A,0xFF52B043},{0xFF1C1C1E,0xFF2C2C2E,0xFF48484A,0xFFFFFFFF,0xFFAEAEB2,0xFF0A84FF},{0xFF111116,0xFF26262E,0xFF3A3A46,0xFFFFFFFF,0xFFB0B0BC,0xFF64D2FF},{0xFFD1D3D9,0xFFFFFFFF,0xFFC7C9D1,0xFF000000,0xFF4A4A52,0xFF0055CC},{0xFF0B1220,0xFF16263F,0xFF24466B,0xFFE8F0FE,0xFF8AA0BC,0xFF4285F4},{0xFF1A0E14,0xFF331A2A,0xFF552A44,0xFFFFE7F2,0xFFC09AB0,0xFFFBBC04},{0xFF14181D,0xFF232A33,0xFF35424F,0xFFEDF2F7,0xFF93A3B3,0xFF5B8DEF},{0xFF0A1420,0xFF16263A,0xFF24405F,0xFFE8F4FE,0xFF8AA6BC,0xFF2EA6FF},{0xFF180A0A,0xFF2E1414,0xFF4F2020,0xFFFFE8E8,0xFFC09A9A,0xFFE53935},{0xFFFFF3E0,0xFFFFFFFF,0xFFFFE0B2,0xFF3E2723,0xFF6D4C41,0xFFD84315},{0xFF000000,0xFF1A1A1A,0xFFFFFF00,0xFFFFFFFF,0xFFFFFFFF,0xFFFFFF00},{0xFF050507,0xFF1E1E26,0xFF343442,0xFFFFFFFF,0xFFB0B0BC,0xFFFFFFFF},{0xFF000000,0xFF0A0A0A,0xFF1A1A1A,0xFFE8E8E8,0xFF777777,0xFFFF5CA8},{0xFF0A0514,0xFF1C1033,0xFF331D5C,0xFFF1EBFF,0xFF9D92C4,0xFFA259FF},{0xFF041414,0xFF0E2E2E,0xFF175050,0xFFE0FFFF,0xFF7AB8B8,0xFF00E5CC},{0xFF041014,0xFF0E2A33,0xFF17505C,0xFFE0F7FF,0xFF7AB0BC,0xFF00D4FF},{0xFF141004,0xFF33240E,0xFF5C4017,0xFFFFF3E0,0xFFBC9A7A,0xFFFFB300},{0xFF050510,0xFF141432,0xFF26265C,0xFFE8E8FF,0xFF9090C4,0xFFFF2E9A},{0xFF12081F,0xFF261040,0xFF3D1A66,0xFFFFE8FF,0xFFB090D0,0xFFFF2E9A},{0xFFE3F2FD,0xFFFFFFFF,0xFFBBDEFB,0xFF102A43,0xFF47617A,0xFF1565C0},{0xFFECEFF1,0xFFFFFFFF,0xFFCFD8DC,0xFF102027,0xFF455A64,0xFF6200EE},{0xFF121212,0xFF1E1E1E,0xFF333333,0xFFFFFFFF,0xFFAAAAAA,0xFFBB86FC},{0xFF1E1E2E,0xFF313244,0xFF45475A,0xFFCDD6F4,0xFFA6ADC8,0xFFCBA6F7},{0xFFEFF1F5,0xFFFFFFFF,0xFFDCE0E8,0xFF4C4F69,0xFF5C5F77,0xFF8839EF},{0xFF2E3440,0xFF3B4252,0xFF4C566A,0xFFECEFF4,0xFFA3B1C6,0xFF88C0D0},{0xFF282A36,0xFF343746,0xFF44475A,0xFFF8F8F2,0xFFA6A6C0,0xFFBD93F9},{0xFF1A1B26,0xFF24283B,0xFF414868,0xFFC0CAF5,0xFF8A93B8,0xFF7AA2F7},{0xFF282828,0xFF3C3836,0xFF504945,0xFFEBDBB2,0xFFA89984,0xFFFE8019},{0xFF002B36,0xFF073642,0xFF0A4A5C,0xFFEEE8D5,0xFF93A1A1,0xFF2AA198},{0xFF191724,0xFF1F1D2E,0xFF2A273F,0xFFE0DEF4,0xFF908CAA,0xFFEBBCBA},{0xFF000000,0xFF121212,0xFF262626,0xFFF5F5F5,0xFF8A8A8A,0xFFFF8A65},{0xFF04121F,0xFF0E2A3F,0xFF17506B,0xFFE0F2FE,0xFF7AA6BC,0xFF38BDF8},{0xFF020A04,0xFF0E2414,0xFF1A4426,0xFFE8FFE9,0xFF8AB096,0xFF4ADE80},{0xFF0A0202,0xFF240E0E,0xFF441A1A,0xFFFFE8E8,0xFFB08A8A,0xFFEF4444},{0xFF0A0802,0xFF241C0E,0xFF44351A,0xFFFFF8E1,0xFFBCA67A,0xFFDAA521},{0xFF020A08,0xFF0E241E,0xFF1A453A,0xFFE6FFF5,0xFF8AB8A8,0xFF2EE6A8},{0xFF0A0502,0xFF26160E,0xFF452A1A,0xFFFFF0E6,0xFFBC9A85,0xFFFF9E64},{0xFF05010F,0xFF1A0A38,0xFF33155E,0xFFF1E9FF,0xFFA38FD1,0xFF8B5CFF},{0xFF050A02,0xFF16260E,0xFF2A451A,0xFFF2FFE6,0xFFA3BC8A,0xFFA6E22E},{0xFFFFE4F1,0xFFFFFFFF,0xFFFFC7E0,0xFF4A1030,0xFF8A4A68,0xFFD81B74},{0xFF0A0E1A,0xFF161E33,0xFF26355C,0xFFE6ECFF,0xFF8FA0C4,0xFF6E8CFF},{0xFF0D0509,0xFF26121E,0xFF452136,0xFFFFE9F3,0xFFBC8FA6,0xFFFF8FBF},{0xFF0E120A,0xFF1E2616,0xFF35452A,0xFFF0F5E6,0xFFA3B38F,0xFF9BC53D},{0xFF120B07,0xFF261A12,0xFF453022,0xFFF5EBE0,0xFFB39A85,0xFFD29B6C},{0xFF0A1216,0xFF1A2A33,0xFF2E4757,0xFFE6F4FF,0xFF8FB0BC,0xFF7FD4FF},{0xFF14060E,0xFF33122A,0xFF57204A,0xFFFFE9F5,0xFFC48FB0,0xFFFF6B35},{0xFFF0EAFB,0xFFFFFFFF,0xFFDCCFF5,0xFF2E1A4A,0xFF6B5A8A,0xFF7C4DFF},{0xFF0E0E10,0xFF1F1A1E,0xFF382C36,0xFFF5EDF2,0xFFA89AA3,0xFFE8A0BF},{0xFF02100A,0xFF0E2A1E,0xFF1A4D36,0xFFE6FFF2,0xFF8AB8A3,0xFF10C98D},{0xFF0A0314,0xFF1E0F38,0xFF381A66,0xFFF3EBFF,0xFFA68FD1,0xFFB388FF},{0xFFFFF0F6,0xFFFFFFFF,0xFFFFD1E8,0xFF4A1030,0xFF8A4A68,0xFFE91E8C},{0xFF000000,0xFF101010,0xFF242424,0xFFFFFFFF,0xFFA8A8A8,0xFFEDEDED},{0xFFF7F3EA,0xFFFFFFFF,0xFFE8DFCE,0xFF26221A,0xFF6B6353,0xFF8A5A2B},{0xFF0A1018,0xFF16222E,0xFF26384A,0xFFE6F0FA,0xFF8FA6BC,0xFF5B9BD5},{0xFF0F0303,0xFF2A0E0A,0xFF4D1A12,0xFFFFEDE6,0xFFBC9485,0xFFFF5722},{0xFF000000,0xFF171221,0xFF2A1B45,0xFFF5F0FF,0xFF9D92B8,0xFFA78BFA}};
 public static final String[] ANIM_PALETTE_NAMES={"Phantom","Neon","Fire","Galaxy","Pastel","Ocean"};
 public static final int[][] ANIM_PALETTES={
  {0xFFA86BFF,0xFFFF6BCE,0xFFE8B7FF,0xFF7C4DFF},
  {0xFF00E5CC,0xFFFF2E9A,0xFFA6E22E,0xFF00D4FF},
  {0xFFFF5722,0xFFFFB300,0xFFFF1744,0xFFFFD54F},
  {0xFF7C4DFF,0xFF448AFF,0xFFE040FB,0xFF69F0AE},
  {0xFFFFB7D5,0xFFB7D5FF,0xFFC3F5D5,0xFFFFE3B3},
  {0xFF38BDF8,0xFF2DD4BF,0xFF818CF8,0xFF67E8F9}};
 public static int animPaletteColor(Context c,int step){
  int pal=Math.max(0,Math.min(ANIM_PALETTES.length-1,i(c,"animPalette",0)));
  int[] cols=ANIM_PALETTES[pal];return cols[Math.floorMod(step,cols.length)];}
 public static final String[] SPACE_ICONS={"\u25cf","\u2726","\u2665","\u2605","\u263e","\u26a1","\u266a","\u273f","\u2301","\u25b2","\u25c6","\u221e","\u2601","\u2691","\u2727","\u25cb"};
 // spaceMode: 0 sleekboard text, 1 icon only, 2 icon + text,
 // 3 my custom text, 4 blank. toggle off = blank no matter what.
 public static String spaceLabel(Context c){
  if(!b(c,"patch_space_logo",true))return "";
  int mode=Math.max(0,Math.min(5,i(c,"spaceMode",0)));
  // mode 5: animated preset (first frame here; the IME cycles frames).
  // Existing customized modes 0-4 are untouched on upgrade.
  if(mode==5)return AppearanceTools.spacePresetFrame(
   AppearanceTools.clampSpacePreset(i(c,"spacePreset",0)),0,false);
  String icon=SPACE_ICONS[Math.max(0,Math.min(SPACE_ICONS.length-1,i(c,"spaceIcon",1)))];
  String custom;try{custom=sp(c).getString("spaceText","cali");}catch(Throwable e){custom="cali";}
  if(custom==null||custom.trim().isEmpty())custom="cali";
  switch(mode){
   case 1:return icon;
   case 2:return icon+"  SleekBoard";
   case 3:return custom.trim();
   case 4:return "";
   default:return "SleekBoard";
  }
 }
 private static String customThemesRawCache=null;
 private static java.util.List<RootTools.ThemeCandidate> customThemesCache=null;
 public static java.util.List<RootTools.ThemeCandidate> customThemes(Context c){
  try{
   String raw=sp(c).getString("customThemes","");
   if(customThemesCache!=null&&raw!=null&&raw.equals(customThemesRawCache))
    return customThemesCache;
   java.util.List<RootTools.ThemeCandidate> parsed=RootTools.parseCustomThemes(raw);
   customThemesRawCache=raw;customThemesCache=parsed;return parsed;
  }catch(Throwable e){return new java.util.ArrayList<>();}
 }
 public static boolean customThemeActive(Context c){
  if(!b(c,"customThemeActive",false))return false;
  int idx=i(c,"customThemeIndex",-1);
  return idx>=0&&idx<customThemes(c).size();
 }
 public static String themeName(Context c){
  int dp=designPreset(c);
  if(dp!=DesignTools.CLASSIC)return DesignTools.NAMES[dp];
  if(customThemeActive(c))return customThemes(c).get(i(c,"customThemeIndex",0)).name+" (imported)";
  return THEME_NAMES[theme(c)];
 }
 // Simple-theme name underneath a full preset (Classic wears it).
 public static String simpleThemeName(Context c){
  if(customThemeActive(c))return customThemes(c).get(i(c,"customThemeIndex",0)).name+" (imported)";
  return THEME_NAMES[theme(c)];
 }
 // Effective colors for ANY built-in theme with the current modifier
 // stack applied (Monet/custom accent/AMOLED/frosted), so theme cards
 // preview exactly what tapping them loads -- not just the selected one.
 /** Full Monet palette from system dynamic colors, wallpaper
  *  prominent color as fallback. Null when unavailable. */
 public static int[] monetPalette(Context c){
  // WallpaperColors first: it is the actual wallpaper, so changing
  // wallpaper always changes the palette. System dynamic colors are
  // the fallback (some ROMs return a stock palette regardless of
  // wallpaper, which read as "Monet doesn't work").
  try{
   if(Build.VERSION.SDK_INT>=27){
    android.app.WallpaperColors wc=((android.app.WallpaperManager)
     c.getSystemService(Context.WALLPAPER_SERVICE))
     .getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM);
    if(wc==null)wc=((android.app.WallpaperManager)
     c.getSystemService(Context.WALLPAPER_SERVICE))
     .getWallpaperColors(android.app.WallpaperManager.FLAG_LOCK);
    if(wc!=null&&wc.getPrimaryColor()!=null){
     int prim=wc.getPrimaryColor().toArgb();
     int sec=wc.getSecondaryColor()!=null?wc.getSecondaryColor().toArgb():0;
     int ter=wc.getTertiaryColor()!=null?wc.getTertiaryColor().toArgb():0;
     return AppearanceTools.monetPalette(prim,sec,ter,0,0);
    }
   }
  }catch(Throwable ignored){}
  if(Build.VERSION.SDK_INT>=31){
   try{
    return AppearanceTools.monetPalette(
     c.getColor(android.R.color.system_accent1_200),
     c.getColor(android.R.color.system_accent2_200),
     c.getColor(android.R.color.system_accent3_200),
     c.getColor(android.R.color.system_neutral1_800),
     c.getColor(android.R.color.system_neutral2_400));
   }catch(Throwable ignored){}
  }
  return null;
 }
 public static boolean monetOn(Context c,int themeIdx){
  return themeIdx==8||b(c,"patch_monet",false);
 }
 public static int[] colorsFor(Context c,int themeIdx){
  int idx=Math.max(0,Math.min(THEMES.length-1,themeIdx));
  int[] base=THEMES[idx];
  Integer monet=null;
  if(monetOn(c,idx)){
   int[] mp=monetPalette(c);
   if(mp!=null){base=mp;monet=mp[5];}
  }
  return AppearanceTools.applyModifiers(base,monet,
   b(c,"patch_custom_accent",false),i(c,"customAccent",0),
   b(c,"patch_amoled",false),b(c,"patch_frosted",false),
   i(c,"transparency",70));
 }
 // Same modifier stack over an imported theme's base colors.
 public static int[] colorsForCustom(Context c,int[] base){
  int[] b0=base!=null&&base.length==6?base:THEMES[theme(c)];
  Integer monet=null;
  if(b(c,"patch_monet",false)){int[] mp=monetPalette(c);if(mp!=null){b0=mp;monet=mp[5];}}
  return AppearanceTools.applyModifiers(b0,monet,
   b(c,"patch_custom_accent",false),i(c,"customAccent",0),
   b(c,"patch_amoled",false),b(c,"patch_frosted",false),
   i(c,"transparency",70));
 }
 // Colors were recomputed on every draw frame: Monet palette
 // (WallpaperManager / system colors) + modifier stack + allocations,
 // ~60x/sec during a press animation. Cache keyed by the prefs that
 // can change the result; the IME also invalidates on window show so
 // a wallpaper change is picked up on reopen.
 private static int[] colorsCache=null;
 private static String colorsCacheKey=null;
 public static void invalidateColors(){colorsCache=null;colorsCacheKey=null;}
 // Theme-maker palette, live from the maker controls.
 public static int[] makerColors(Context c){
  int bg=i(c,"makerBg",DesignTools.MAKER_DEF_BG);
  int key=i(c,"makerKey",DesignTools.MAKER_DEF_KEY);
  int acc=i(c,"makerAccent",DesignTools.MAKER_DEF_ACCENT);
  return new int[]{bg,key,AppearanceTools.shade(key,.22f),
   0xFFF7F4FF,AppearanceTools.blendOver(0xFFFFFFFF,bg,110),acc};
 }
 public static int[] colors(Context c){
  String key=designPreset(c)+"|"+theme(c)+"|"+b(c,"patch_mech",true)+"|"+i(c,"mechPalette",-1)
   +"|"+i(c,"mechMode",0)+"|"+i(c,"mechPoints",0)+"|"+b(c,"customThemeActive",false)+"|"+i(c,"customThemeIndex",-1)
   +"|"+b(c,"patch_monet",false)+"|"+b(c,"patch_custom_accent",false)
   +"|"+i(c,"customAccent",0)+"|"+b(c,"patch_amoled",false)
   +"|"+b(c,"patch_frosted",false)+"|"+i(c,"transparency",70)
   +"|"+i(c,"makerBg",0)+"|"+i(c,"makerKey",0)+"|"+i(c,"makerAccent",0)
   +"|"+sp(c).getString("customThemes","").length();
  if(colorsCache!=null&&key.equals(colorsCacheKey))return colorsCache;
  int[] out;
  int dp=designPreset(c);
  if(dp==DesignTools.CUSTOM){
   out=makerColors(c);
   colorsCache=out;colorsCacheKey=key;
   return out;
  }
  if(dp!=DesignTools.CLASSIC){
   // Full preset owns the palette exactly as picked; a custom
   // accent the user turned on still rides on top, visibly.
   out=DesignTools.palette(dp).clone();
   if(b(c,"patch_custom_accent",false)&&i(c,"customAccent",0)!=0)
    out[5]=i(c,"customAccent",0);
   colorsCache=out;colorsCacheKey=key;
   return out;
  }
  int mechPal=i(c,"mechPalette",-1);
  if(b(c,"patch_mech",true)&&mechPal>=0){
   int mode=Math.max(0,Math.min(2,i(c,"mechMode",0)));
   // 0..21 color themes, 100.. signature (locked falls back)
   if(mechPal>=100&&MechTools.signatureUnlocked(mechPal-100,i(c,"mechPoints",0)))
    out=MechTools.signaturePalette(mechPal-100,mode);
   else if(mechPal<100)out=MechTools.themePalette(mechPal,mode);
   else out=colorsFor(c,theme(c));
   if(b(c,"patch_custom_accent",false)&&i(c,"customAccent",0)!=0)
    out[5]=i(c,"customAccent",0);
  }
  else if(customThemeActive(c))
   out=colorsForCustom(c,customThemes(c).get(i(c,"customThemeIndex",0)).colors);
  else out=colorsFor(c,theme(c));
  colorsCache=out;colorsCacheKey=key;
  return out;
 }
}
