import com.sleekkeyboard.app.TypingTools;
import java.util.*;
public class TypingToolsTest{
 static int n=0,f=0;
 static void ok(boolean c,String name){n++;if(!c){f++;System.out.println("FAIL "+name);}}
 public static void main(String[] a){
  // space: slow tap, drift, fast tap all commit exactly once (decision)
  ok(TypingTools.shouldCommitTap("space",900,3,2,false,false,false),"slow space commits");
  ok(TypingTools.shouldCommitTap("space",60,18,10,false,false,false),"drift space commits");
  ok(!TypingTools.shouldCommitTap("space",300,80,0,false,true,false),"cursor swipe suppresses");
  ok(!TypingTools.shouldCommitTap("space",700,0,0,true,false,false),"picker longpress suppresses");
  ok(TypingTools.shouldCommitTap("char:a",80,30,20,false,false,false),"letter drift commits down key");
  ok(!TypingTools.isCursorSwipe(20,24),"small drift not cursor");
  ok(TypingTools.isCursorSwipe(24,24),"24dp cursor");
  ok(!TypingTools.isHideSwipe(50,72),"small down not hide");
  // pointer order
  TypingTools.CommitOrder o=new TypingTools.CommitOrder();
  o.down(1,100);o.down(2,130);
  ok(o.canCommit(1,100,140,90),"earliest commits");
  ok(!o.canCommit(2,130,140,90),"later waits briefly");
  ok(o.canCommit(2,130,250,90),"later timeout commits");
  o.done(1);ok(o.canCommit(2,130,140,90),"after done commits");
  // spatial scoring
  ok(TypingTools.weightedDist("teh","the")<0.8,"transposition cheap");
  ok(TypingTools.weightedDist("helo","hello")<=1.0,"insertion");
  ok(TypingTools.weightedDist("keybord","keyboard")<=1.0,"missing a");
  ok(TypingTools.adjacent('g','h'),"adjacent gh");
  ok(!TypingTools.adjacent('q','p'),"far qp");
  ok(TypingTools.weightedDist("cat","car")<TypingTools.weightedDist("cat","cup"),"spatial ranking");
  // protected tokens
  ok(TypingTools.protectedToken("user@example"),"email protected");
  ok(TypingTools.protectedToken("abc123"),"code protected");
  ok(TypingTools.protectedToken("McDonald"),"internal cap protected");
  ok(!TypingTools.protectedToken("hello"),"plain not protected");
  ok(!TypingTools.protectedToken("Hello"),"sentence cap not protected");
  // learned decay
  long now=System.currentTimeMillis();
  ok(TypingTools.learnedWeight(10,now,now)>TypingTools.learnedWeight(10,now-180L*86400000,now),"decay");
  ok(TypingTools.learnedWeight(0,now,now)==0,"zero learned");
  // dedupe
  ok(TypingTools.dedupe(Arrays.asList("Hello","hello","help","help","hey"),3).size()==3,"dedupe");
  // simulated fast typing sequence: every space decision commits
  int commits=0;
  for(int i=0;i<200;i++){
   if(TypingTools.shouldCommitTap("space",40+i%500,(i%17)-8,(i%11)-5,false,false,false))commits++;
  }
  ok(commits==200,"200/200 space taps commit");
  // diagnostics
  TypingTools.Diag.enabled=true;TypingTools.Diag.clear();TypingTools.Diag.spaceDown();TypingTools.Diag.spaceCommit("test");
  ok(TypingTools.Diag.report().contains("commits=1"),"diag report");
  // correct-on-space toggle
  ok(TypingTools.shouldCorrectOnEnding(" ",true),"space corrects when on");
  ok(!TypingTools.shouldCorrectOnEnding(" ",false),"space never corrects when off");
  ok(TypingTools.shouldCorrectOnEnding(".",false),"punct still corrects");
  ok(TypingTools.shouldCorrectOnEnding(",",false),"comma still corrects");
  ok(!TypingTools.shouldCorrectOnEnding("a",true),"letter ending no correct");
  ok(!TypingTools.shouldCorrectOnEnding(null,true),"null ending safe");
  // spelled-out auto-protect
  ok(TypingTools.deliberateSpelling("phantom",2,false),"edited twice = spelled out");
  ok(!TypingTools.deliberateSpelling("phantom",1,false),"one edit not enough");
  ok(TypingTools.deliberateSpelling("phantom",0,true),"undone fix = spelled out");
  ok(!TypingTools.deliberateSpelling("hi",5,true),"short word not protected");
  ok(!TypingTools.deliberateSpelling(null,5,true),"null word safe");
  // accidentally saved misspellings
  java.util.Set<String> dict=new java.util.HashSet<>(Arrays.asList("the","hello","keyboard","friend","phantom","receive"));
  java.util.Map<String,String> fixes=new java.util.HashMap<>();fixes.put("teh","the");fixes.put("recieve","receive");
  ok("the".equals(TypingTools.likelyMisspelling("teh",3,dict,fixes)),"known typo flagged");
  ok("hello".equals(TypingTools.likelyMisspelling("helo",2,dict,fixes)),"one-slip learned flagged");
  ok(TypingTools.likelyMisspelling("teh",99,dict,fixes)==null,"explicit star word kept");
  ok(TypingTools.likelyMisspelling("phantom",2,dict,fixes)==null,"real word kept");
  ok(TypingTools.likelyMisspelling("cali",5,dict,fixes)==null,"name/slang kept");
  dict.add("call");
  ok(TypingTools.likelyMisspelling("cali",5,dict,fixes)==null,"cali not flagged as call");
  ok("friend".equals(TypingTools.likelyMisspelling("freind",2,dict,fixes)),"transposition learned flagged");
  ok(TypingTools.likelyMisspelling("sleekboard",2,dict,fixes)==null,"far word kept");
  ok(TypingTools.likelyMisspelling("don't",2,dict,fixes)==null,"contraction kept");
  // prediction subsequence
  ok(TypingTools.subsequence("helo","hello"),"dropped letter subsequence");
  ok(TypingTools.subsequence("kybrd","keyboard"),"scrambled-drop subsequence");
  ok(!TypingTools.subsequence("xyz","hello"),"no subsequence");
  ok(!TypingTools.subsequence("ello","hello"),"first letter must match");
  // v0.18.4 correction perfection: typo table must fix confidently
  String[][] typoTable={{"teh","the"},{"recieve","receive"},{"realy","really"},
   {"happend","happened"},{"writting","writing"},{"finaly","finally"},
   {"helo","hello"},{"sory","sorry"},{"mony","money"},{"hungy","hungry"},
   {"keybord","keyboard"},{"mesage","message"},{"instal","install"},
   {"updte","update"},{"versoin","version"},{"setings","settings"},
   {"corect","correct"},{"predction","prediction"},{"dictinary","dictionary"},
   {"welcom","welcome"},{"goin","going"},{"makin","making"},{"readin","reading"},
   {"thnaks","thanks"},{"pleese","please"},{"becuse","because"},
   {"freind","friend"},{"tomorow","tomorrow"},{"goverment","government"},
   {"libary","library"},{"langage","language"},{"peopel","people"},
   {"wierd","weird"},{"rember","remember"}};
  for(String[] t:typoTable){
   java.util.List<TypingTools.Candidate> c=
    TypingTools.rankedCorrections(t[0],null,null,null,null,null,null,null);
   ok(!c.isEmpty()&&c.get(0).word.equals(t[1])
     &&TypingTools.correctionConfident(t[0],c,
       TypingTools.FIXES.containsKey(t[0]),1),
     "typo "+t[0]+" -> "+t[1]+" got "+c);
  }
  // long-word correction: target must exist + confidence must fire
  String[][] longTable={{"autocorect","autocorrect"},{"keybaord","keyboard"},
   {"notificaton","notification"},{"instalation","installation"},
   {"congratulationss","congratulations"},{"unfortunatley","unfortunately"},
   {"seperately","separately"},{"embarassing","embarrassing"},
   {"freindship","friendship"},{"relatonship","relationship"},
   {"intersting","interesting"},{"wonderfull","wonderful"},
   {"supposably","supposedly"},{"absolutley","absolutely"},
   {"forgoten","forgotten"},{"carefull","careful"},{"hopefull","hopeful"},
   {"rembering","remembering"},{"somehting","something"},
   {"everyhting","everything"},{"togehter","together"},
   {"importnat","important"},{"diffrent","different"},
   {"understnad","understand"},{"beautful","beautiful"},
   {"definitley","definitely"},{"probally","probably"},
   {"notifcations","notifications"},{"setttings","settings"},
   {"predctions","predictions"},{"autocorrectt","autocorrect"}};
  for(String[] t:longTable){
   java.util.List<TypingTools.Candidate> c=
    TypingTools.rankedCorrections(t[0],null,null,null,null,null,null,null);
   ok(!c.isEmpty()&&c.get(0).word.equals(t[1])
     &&TypingTools.correctionConfident(t[0],c,
       TypingTools.FIXES.containsKey(t[0]),1),
     "long typo "+t[0]+" -> "+t[1]+" got "+c);
  }
  ok(TypingTools.rankedCorrections("congrats",null,null,null,null,null,null,null).isEmpty(),
   "slang congrats kept");
  // v0.19.3: slang/everyday words never rewritten (bruh->brush etc)
  for(String w:new String[]{"bruh","ight","yeet","finna","lowkey","deadass",
    "viper","discord","spotify","martinez","glasses","meds","pics","info",
    "prob","def","fav","thru","tho","wtf","idk","ngl","smh","laggy",
    "bricked","esim","magisk","akita"})
   ok(TypingTools.DICT_SET.contains(w)
     &&TypingTools.rankedCorrections(w,null,null,null,null,null,null,null).isEmpty(),
     "slang kept "+w);
  ok(TypingTools.FIXES.get("pls")==null&&TypingTools.FIXES.get("thx")==null
    &&TypingTools.FIXES.get("msg")==null&&TypingTools.FIXES.get("goin")==null,
   "slang not force-fixed");
  // real typos still confident after margin tightening
  for(String[] t:new String[][]{{"trasb","trash"},{"teh","the"},
    {"keybord","keyboard"},{"autocorect","autocorrect"},{"hellp","hello"}}){
   java.util.List<TypingTools.Candidate> c=
    TypingTools.rankedCorrections(t[0],null,null,null,null,null,null,null);
   ok(!c.isEmpty()&&c.get(0).word.equals(t[1])
     &&TypingTools.correctionConfident(t[0],c,
       TypingTools.FIXES.containsKey(t[0]),1),
     "still fixes "+t[0]+" -> "+t[1]+" got "+c);
  }
  // dictionary expanded + deduped, tech vocab present
  ok(TypingTools.DICTIONARY.length>3000,"dictionary expanded "+TypingTools.DICTIONARY.length);
  ok(TypingTools.DICTIONARY.length==TypingTools.DICT_SET.size(),"dictionary deduped");
  for(String w:new String[]{"install","update","settings","version","correct",
    "prediction","dictionary","welcome","download","upload","account","cali"})
   ok(TypingTools.DICT_SET.contains(w),"dict has "+w);
  // valid words not mangled
  for(String w:new String[]{"cali","phantom","sleek","hello","cat","form","from",
    "install","settings","welcome","weird"})
   ok(TypingTools.rankedCorrections(w,null,null,null,null,null,null,null).isEmpty(),
     "valid kept "+w);
  // first-letter penalty: rember -> remember, not member
  ok(TypingTools.firstLetterPenalty("rember","member")>0,"first letter penalized");
  ok(TypingTools.firstLetterPenalty("hte","the")==0,"transposition not penalized");
  // capitalized names protected before correction
  ok(TypingTools.isCapitalizedName("Cali",false,true)==false,"dict name not flagged");
  ok(TypingTools.isCapitalizedName("Martinez",false,false),"name mid-sentence");
  ok(!TypingTools.isCapitalizedName("Martinez",true,false),"sentence start not name");
  ok(!TypingTools.isCapitalizedName("martinez",false,false),"lowercase not name");
  // learned substitution typo loses immunity; explicit star kept
  java.util.Map<String,Integer> ud=new java.util.HashMap<>();ud.put("hellp",5);
  ok("hello".equals(TypingTools.likelyMisspelling("hellp",5,
    TypingTools.DICT_SET,TypingTools.FIXES)),"substitution typo flagged");
  ok(!TypingTools.rankedCorrections("hellp",ud,null,null,null,null,null,null).isEmpty(),
   "learned substitution still correctable");
  ok(TypingTools.likelyMisspelling("hellp",99,
    TypingTools.DICT_SET,TypingTools.FIXES)==null,"star word kept");
  ok(TypingTools.likelyMisspelling("sara",5,
    TypingTools.DICT_SET,TypingTools.FIXES)==null,"name sara kept");
  // saved emails: detect / extract / rank / dedupe / learn
  ok(TypingTools.isEmail("cali@example.com"),"email valid");
  ok(!TypingTools.isEmail("cali@example"),"email needs tld");
  ok(!TypingTools.isEmail("cali@@example.com"),"email one @");
  ok(!TypingTools.isEmail("@example.com"),"email local required");
  ok(!TypingTools.isEmail("cali@.com"),"email domain required");
  ok(TypingTools.extractEmails("mail Cali@Example.com, or bob@test.org.")
    .equals(Arrays.asList("cali@example.com","bob@test.org")),"extract emails");
  long now2=System.currentTimeMillis();
  java.util.List<TypingTools.EmailEntry> emails=new ArrayList<>();
  emails=TypingTools.learnEmail(emails,"Cali@Example.com",now2-86400000L,50);
  emails=TypingTools.learnEmail(emails,"cali@example.com",now2,50);
  emails=TypingTools.learnEmail(emails,"bob@test.org",now2,50);
  ok(emails.size()==2,"email dedupe case-insensitive");
  ok(TypingTools.rankEmails("cal",emails,now2,3)
    .equals(Arrays.asList("cali@example.com")),"email prefix rank");
  ok(TypingTools.rankEmails("cali@ex",emails,now2,3)
    .equals(Arrays.asList("cali@example.com")),"email domain rank");
  ok(TypingTools.rankEmails("cali@example.com",emails,now2,3).isEmpty(),
   "complete email not re-suggested");
  ok(TypingTools.parseEmails(TypingTools.serializeEmails(emails)).size()==2,
   "email serialize roundtrip");
  ok("cali@ex".equals(TypingTools.emailFragment("write cali@ex")),
   "email fragment");
  // login field, nothing typed: top saved addresses offered
  ok(TypingTools.rankEmails("",emails,now2,3).size()==2,
   "empty fragment offers saved emails");
  ok(TypingTools.rankEmails("c",emails,now2,3).isEmpty(),
   "one letter too little for email rank");
  ok("ca".equals(TypingTools.emailFragment("ca")),
   "email prefix fragment before @");
    // gboard word storage / prediction / strip / length classes
  ok(TypingTools.wordClass("cat")==0&&TypingTools.wordClass("hello")==1
    &&TypingTools.wordClass("keyboard")==2,"word classes short/med/long");
  java.util.Map<String,String> sc=TypingTools.parseShortcuts("omw=on my way\nbad line\nTY=thank you");
  ok("on my way".equals(sc.get("omw"))&&"thank you".equals(sc.get("ty"))
    &&sc.size()==2,"personal shortcuts parse");
  ok(TypingTools.parseShortcuts(TypingTools.serializeShortcuts(sc)).equals(sc),
    "shortcuts roundtrip");
  java.util.Map<String,Integer> tri=new java.util.HashMap<>();
  tri.put("thank>you>so",5);tri.put("thank>you>for",2);tri.put("thank>you",9);
  ok(TypingTools.topNext(tri,"thank>you",3).equals(Arrays.asList("so","for")),
    "trigram next-word");
  ok(TypingTools.gboardStrip("teh","the",Arrays.asList("them"),
    Arrays.asList("tea"),3).equals(Arrays.asList("teh","the","them")),
    "gboard strip typed|fix|alt");
  // short/medium/long correction behavior
  ok(TypingTools.correctionCap(3)<TypingTools.correctionCap(6)
    &&TypingTools.correctionCap(6)<TypingTools.correctionCap(10),
    "correction cap grows with length");
  System.out.println("TypingToolsTest "+(n-f)+"/"+n);
  if(f>0)System.exit(1);
 }
}
