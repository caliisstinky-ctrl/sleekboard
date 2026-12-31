import com.sleekkeyboard.app.SettingsCatalog;
import java.util.*;
public class SettingsCatalogTest{
 static int n=0,f=0;
 static void ok(boolean c,String name){n++;if(!c){f++;System.out.println("FAIL "+name);}}
 public static void main(String[] a){
  ok(SettingsCatalog.TABS.length==8,"8 plain categories");
  ok(SettingsCatalog.TAB_ICONS.length==8,"category icons match");
  ok(SettingsCatalog.TAB_SUB.length==SettingsCatalog.TABS.length,"tab subs match");
  // every section in exactly one tab, no duplicate sections
  Set<String> seen=new HashSet<>();
  for(String[] row:SettingsCatalog.SECTION_TAB){
   ok(seen.add(row[0]),"section unique "+row[0]);
   int tab=Integer.parseInt(row[1]);
   ok(tab>=0&&tab<SettingsCatalog.TABS.length,"section tab in range "+row[0]);
   ok(SettingsCatalog.tabForSection(row[0])==tab,"tabForSection "+row[0]);
   ok(SettingsCatalog.sectionInTab(row[0],tab),"sectionInTab "+row[0]);
  }
  // correlating homes
  ok(SettingsCatalog.TABS[SettingsCatalog.tabForSection("Clipboard")].equals("Clipboard"),"clipboard own tab");
  ok(SettingsCatalog.TABS[SettingsCatalog.tabForSection("Toolbar & hub")].equals("Toolbar & editing"),"toolbar with editing");
  ok(SettingsCatalog.TABS[SettingsCatalog.tabForSection("Advanced")].equals("Advanced"),"advanced category");
  ok(SettingsCatalog.TABS[SettingsCatalog.tabForSection("Autocorrect")].equals("Typing & correction"),"autocorrect in typing");
  ok(SettingsCatalog.TABS[SettingsCatalog.tabForSection("Glide typing")].equals("Typing & correction"),"glide in typing");
  ok(SettingsCatalog.TABS[SettingsCatalog.tabForSection("Languages & layout")].equals("Languages & layout"),"languages category");
  ok(SettingsCatalog.TABS[SettingsCatalog.tabForSection("Theme")].equals("Look & size"),"theme in look");
  ok(SettingsCatalog.TABS[SettingsCatalog.tabForSection("Voice typing")].equals("Emoji & voice"),"voice with emoji");
  ok(SettingsCatalog.TABS[SettingsCatalog.tabForSection("Emoji")].equals("Emoji & voice"),"emoji category");
  ok(SettingsCatalog.TABS[SettingsCatalog.tabForSection("Preferences")].equals("Look & size"),"preferences in look");
    ok(SettingsCatalog.tabForSection(null)==0,"null section safe");
  ok(SettingsCatalog.tabForSection("nope")==0,"unknown section safe");
  ok(SettingsCatalog.clampTab(-3)==0,"clamp tab low");
  ok(SettingsCatalog.clampTab(99)==7,"clamp tab high");
  // slider specs shipped in v0.17.0
  int[][] sliders={{62,135,86},{75,135,94},{0,12,3},{0,48,4},{0,24,10},
   {200,700,300},{60,100,100},{70,140,100},{0,100,30},{0,4,1},
   {5,100,20},{0,50,20},{70,160,100},{1,5,3},{0,100,50},
   {10,255,120},{3,7,5},{30,100,70},{50,200,100},{10,100,100},
   {0,120,48},{60,100,88},{0,120,24},{50,120,70},
   {25,300,150},{0,200,100},{0,200,100}};
  for(int[] sp:sliders)ok(SettingsCatalog.sliderSpecOk(sp[0],sp[1],sp[2]),
   "slider spec "+sp[0]+"-"+sp[1]+" def "+sp[2]);
  ok(!SettingsCatalog.sliderSpecOk(5,5,5),"degenerate slider rejected");
  ok(!SettingsCatalog.sliderSpecOk(0,10,11),"default out of range rejected");
  ok(SettingsCatalog.clampSlider(-1,0,10)==0,"clamp slider low");
  ok(SettingsCatalog.clampSlider(99,0,10)==10,"clamp slider high");
  ok(SettingsCatalog.clampSlider(5,0,10)==5,"clamp slider mid");
  // suggestion count
  ok(SettingsCatalog.clampSuggCount(0)==1,"sugg min");
  ok(SettingsCatalog.clampSuggCount(3)==3,"sugg default");
  ok(SettingsCatalog.clampSuggCount(9)==5,"sugg max");
  // search across tabs, multi-word
  ok(SettingsCatalog.matches("","Autocorrect","Autocorrect","fixes"),"empty query matches");
  ok(SettingsCatalog.matches("clip","Clipboard","Quick Paste Chip","copy pops up"),"clip search");
  ok(SettingsCatalog.matches("toolbar hub","Toolbar & hub","One-Button Hub Toolbar","one button"),"multi word tab search");
  ok(SettingsCatalog.matches("mic","Voice typing","Voice Typing Button","phone does the listening"),"mic alias finds voice");
  ok(SettingsCatalog.matches("colour","Theme","Monet (Material You)","palette from wallpaper"),"colour alias finds monet");
  ok(SettingsCatalog.matches("swipe","Glide typing","Glide Typing","through the letters"),"swipe alias finds glide");
  ok(SettingsCatalog.matches("paste","Clipboard","Quick Paste Chip","copy pops up"),"paste alias finds clip");
  ok(SettingsCatalog.migrateTab(2)==1&&SettingsCatalog.migrateTab(11)==7&&SettingsCatalog.migrateTab(99)==2,"old category migration");
  ok(SettingsCatalog.tabForName("Clipboard")==5&&SettingsCatalog.tabForName("nope")==-1,"category by name");
  ok(SettingsCatalog.matches("advanced","Advanced","Dev Tab","diagnostics"),"root search finds dev");
  ok(!SettingsCatalog.matches("banana","Autocorrect","Autocorrect","fixes"),"no match");
  ok(SettingsCatalog.matches(null,"Typing","Autocorrect","fixes"),"null query safe");
  System.out.println("SettingsCatalogTest "+(n-f)+"/"+n);
  if(f>0)System.exit(1);
 }
}
