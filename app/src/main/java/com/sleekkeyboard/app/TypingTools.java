package com.sleekkeyboard.app;
import java.util.*;
/** Pure typing-core logic: touch decisions, spatial scoring, diagnostics. */
public final class TypingTools {
 private TypingTools(){}
 public static final class Diag {
  // Off by default: synchronized deque + string building on every
  // touch down/move/commit was pure hot-path overhead. The IME turns
  // this on only when a dev diagnostics toggle is on.
  public static volatile boolean enabled=false;
  private static final ArrayDeque<String> EVENTS=new ArrayDeque<>();
  private static int spaceDown,spaceCommit,spaceDropped,cancelled;
  public static synchronized void log(String s){
   if(!enabled)return;
   EVENTS.addLast(System.currentTimeMillis()+" "+s);
   while(EVENTS.size()>160)EVENTS.removeFirst();
  }
  public static synchronized void spaceDown(){if(!enabled)return;spaceDown++;log("space down #"+spaceDown);}
  public static synchronized void spaceCommit(String why){if(!enabled)return;spaceCommit++;log("space commit #"+spaceCommit+" "+why);}
  public static synchronized void spaceDropped(String why){if(!enabled)return;spaceDropped++;log("SPACE DROPPED "+why);}
  public static synchronized void cancelled(String key){if(!enabled)return;cancelled++;log("pointer cancelled key="+key);}
  public static synchronized String report(){
   StringBuilder b=new StringBuilder();
   b.append("space downs=").append(spaceDown).append(" commits=").append(spaceCommit)
    .append(" dropped=").append(spaceDropped).append(" cancels=").append(cancelled).append("\n");
   for(String e:EVENTS)b.append(e).append("\n");
   return b.toString();
  }
  public static synchronized void clear(){EVENTS.clear();spaceDown=spaceCommit=spaceDropped=cancelled=0;}
 }
 /** A tap commits the key it started on. Drift never retargets space. */
 public static boolean shouldCommitTap(String downKey,long durationMs,float dx,float dy,
   boolean longFired,boolean cursorMoved,boolean glide){
  if(downKey==null||glide)return false;
  if("space".equals(downKey))return !cursorMoved&&!longFired;
  return !longFired;
 }
 public static boolean isCursorSwipe(float totalDx,float thresholdPx){
  return Math.abs(totalDx)>=Math.max(1f,thresholdPx);
 }
 public static boolean isHideSwipe(float totalDy,float thresholdPx){
  return totalDy>=Math.max(1f,thresholdPx);
 }
 /** Order overlapping pointer commits by down time. */
 public static final class CommitOrder {
  private final TreeMap<Long,Integer> pending=new TreeMap<>();
  public synchronized void down(int pointerId,long at){pending.put(at,pointerId);}
  public synchronized boolean canCommit(int pointerId,long at,long now,long maxWaitMs){
   Map.Entry<Long,Integer> first=pending.firstEntry();
   if(first==null||first.getValue()==pointerId)return true;
   return now-first.getKey()>maxWaitMs;
  }
  public synchronized void done(int pointerId){
   pending.values().removeIf(v->v==pointerId);
  }
  public synchronized int size(){return pending.size();}
 }
 static final String[] ROWS={"qwertyuiop","asdfghjkl","zxcvbnm"};
 public static double keyDistance(char a,char b){
  if(a==b)return 0;
  int pa=pos(a),pb=pos(b);
  if(pa<0||pb<0)return 3;
  double dx=(pa%16)-(pb%16)+((pa/16)-(pb/16))*0.35,dy=(pa/16)-(pb/16);
  return Math.hypot(dx,dy);
 }
 private static final int[] POS=buildPos();
 private static int[] buildPos(){
  int[] p=new int[128];java.util.Arrays.fill(p,-1);
  for(int r=0;r<ROWS.length;r++)
   for(int i=0;i<ROWS[r].length();i++)p[ROWS[r].charAt(i)]=r*16+i;
  return p;
 }
 static int pos(char c){
  c=Character.toLowerCase(c);
  return c<128?POS[c]:-1;
 }
 public static boolean adjacent(char a,char b){return keyDistance(a,b)<=1.45;}
 public static boolean isWordChars(String w){
  if(w==null||w.isEmpty())return false;
  for(int i=0;i<w.length();i++){char c=w.charAt(i);
   if(!((c>='a'&&c<='z')||c=='\''))return false;}
  return true;
 }
 public static double weightedDist(String a,String b){
  return weightedDistCapped(a,b,Double.MAX_VALUE);
 }
 // Reused DP rows: weightedDistCapped runs hundreds of times per
 // keystroke; allocating 3 double[] per candidate was GC churn.
 private static final ThreadLocal<double[][]> DIST_ROWS=
  ThreadLocal.withInitial(()->new double[3][64]);
 /** Weighted edit distance with early exit past cap: three rolling
  *  rows instead of a full matrix, so scanning the whole dictionary
  *  per keystroke stays allocation-light. Returns >cap when capped. */
 public static double weightedDistCapped(String a,String b,double cap){
  return weightedDistCapped(a,b,b.length(),cap);
 }
 /** Distance to b[0..blen) without substring allocation. */
 public static double weightedDistCapped(String a,String b,int blen,double cap){
  int la=a.length(),lb=blen;
  if(Math.abs(la-lb)>cap)return cap+1;
  double[][] rows=DIST_ROWS.get();
  if(rows[0].length<lb+1){rows[0]=new double[lb+16];rows[1]=new double[lb+16];rows[2]=new double[lb+16];}
  double[] prev2=rows[2],prev=rows[0],cur=rows[1];
  for(int j=0;j<=lb;j++)prev[j]=j;
  for(int i=1;i<=la;i++){
   cur[0]=i;double rowMin=cur[0];
   for(int j=1;j<=lb;j++){
    char ca=a.charAt(i-1),cb=b.charAt(j-1);
    double sub=ca==cb?0:Math.min(1.0,0.28+keyDistance(ca,cb)*0.28);
    cur[j]=Math.min(Math.min(prev[j]+1,cur[j-1]+1),prev[j-1]+sub);
    if(i>1&&j>1&&ca==b.charAt(j-2)&&a.charAt(i-2)==cb)
     cur[j]=Math.min(cur[j],prev2[j-2]+0.55);
    if(cur[j]<rowMin)rowMin=cur[j];
   }
   if(rowMin>cap)return cap+1;
   double[] t=prev2;prev2=prev;prev=cur;cur=t;
  }
  return prev[lb];
 }
 public static boolean protectedToken(String typed){
  if(typed==null||typed.isEmpty())return true;
  if(typed.contains("@")||typed.contains("/")||typed.contains("_")||typed.contains("#"))return true;
  boolean digit=false,letter=false,internalCap=false;
  for(int i=0;i<typed.length();i++){char c=typed.charAt(i);
   if(Character.isDigit(c))digit=true;
   if(Character.isLetter(c)){letter=true;if(i>0&&Character.isUpperCase(c))internalCap=true;}
  }
  return digit&&letter||internalCap;
 }
 public static double learnedWeight(int count,long learnedAt,long now){
  if(count<=0)return 0;
  double ageDays=learnedAt<=0?0:Math.max(0,(now-learnedAt)/86400000.0);
  double decay=Math.pow(0.5,ageDays/90.0);
  return Math.min(0.9,Math.log1p(count)*0.28)*decay;
 }
 /** Space is the big one: this toggle stops ALL replacement on space
  *  (autocorrect + shorthand expansion). Punctuation still corrects. */
 public static boolean shouldCorrectOnEnding(String ending,boolean correctOnSpace){
  if(ending==null)return false;
  if(ending.equals(" "))return correctOnSpace;
  return ending.length()==1&&".,!?;:".contains(ending);
 }
 /** Spelled-out protection: you backspaced and retyped letters inside
  *  the same word, or undid a fix and spaced the same word again --
  *  that word was spelled on purpose, keep it exactly as typed. */
 public static boolean deliberateSpelling(String word,int editsInWord,boolean undoneBefore){
  if(word==null||word.length()<3)return false;
  return undoneBefore||editsInWord>=2;
 }
 /** A learned word that looks like an accidentally saved misspelling:
  *  not a real dictionary word, not explicitly added (count>=90 is the
  *  star/personal-dictionary tier), and either a known typo or one
  *  cheap slip away from a real word. Returns the likely intended
  *  word, or null when the learned word looks legit (names, slang). */
 // v0.18.9 perf: this scanned the whole dictionary (with a
 // toCharArray+sort per same-length word) and was called once per
 // LEARNED word per keystroke -- 200 learned words = ~29ms on a
 // desktop JVM, far worse on-device. Result only depends on the
 // word (count only gates >=90), so cache it; scan one length
 // bucket; anagram check via precomputed signatures.
 private static final Map<String,String> SUSPECT_CACHE=new HashMap<>();
 private static boolean anagram(String a,String b,int[] base,int[] work){
  // a,b same length, lowercase a-z (apostrophes already excluded)
  System.arraycopy(base,0,work,0,26);
  for(int i=0;i<b.length();i++){char c=b.charAt(i);
   if(c<'a'||c>'z'||--work[c-'a']<0)return false;}
  return true;
 }
 public static String likelyMisspelling(String word,int count,
   java.util.Set<String> dict,java.util.Map<String,String> fixes){
  if(word==null||count>=90)return null;
  String w=word.toLowerCase(Locale.US);
  if(w.length()<3||!isWordChars(w)||w.contains("'"))return null;
  if(dict!=null&&dict.contains(w))return null;
  if(fixes!=null&&fixes.containsKey(w))return fixes.get(w);
  if(dict==null)return null;
  boolean cacheable=dict==DICT_SET&&fixes==FIXES;
  if(cacheable&&SUSPECT_CACHE.containsKey(w))return SUSPECT_CACHE.get(w);
  String best=null;double bestD=99,secondD=99;
  int[] base=new int[26],work=new int[26];
  for(int i=0;i<w.length();i++)base[w.charAt(i)-'a']++;
  java.util.List<Integer> bucket=cacheable
   ?dictIndicesNearLength(w.length(),1):null;
  int n=cacheable?bucket.size():0;
  for(int bi=0;cacheable?bi<n:true;bi++){
   String cand;
   if(cacheable)cand=DICTIONARY[bucket.get(bi)];
   else{ // custom dict (tests): fall through to full scan below
    cand=null;break;
   }
   if(cand.length()<3||cand.contains("'"))continue;
   if(cand.length()==w.length()){
    if(!anagram(w,cand,base,work)){
     // Substitution typo learned twice used to gain immunity.
     // Flag only the clear slip shape: same first letter, exactly
     // one differing letter, that letter is a neighboring key, and
     // the real word is a common one (hellp -> hello). Names/slang
     // (cali vs call: cali is in the dictionary; sara, mike, jon)
     // do not match that shape and stay kept.
     if(w.length()<4||cand.charAt(0)!=w.charAt(0)
       ||!COMMON.contains(cand))continue;
     int diffs=0,diffAt=-1;
     for(int i=0;i<w.length();i++)
      if(w.charAt(i)!=cand.charAt(i)){diffs++;diffAt=i;}
     if(diffs!=1||!adjacent(w.charAt(diffAt),cand.charAt(diffAt)))continue;
    }
   }
   double d=weightedDistCapped(w,cand,1.0);
   if(d<bestD){secondD=bestD;bestD=d;best=cand;}
   else if(d<secondD)secondD=d;
  }
  if(!cacheable){
   // Custom dictionary (unit tests): same logic, full scan.
   for(String cand:dict){
    if(cand.length()<3||cand.contains("'")||Math.abs(cand.length()-w.length())>1)continue;
    if(cand.length()==w.length()&&!anagram(w,cand,base,work)){
     if(w.length()<4||cand.charAt(0)!=w.charAt(0)
       ||!COMMON.contains(cand))continue;
     int diffs=0,diffAt=-1;
     for(int i=0;i<w.length();i++)
      if(w.charAt(i)!=cand.charAt(i)){diffs++;diffAt=i;}
     if(diffs!=1||!adjacent(w.charAt(diffAt),cand.charAt(diffAt)))continue;
    }
    double d=weightedDistCapped(w,cand,1.0);
    if(d<bestD){secondD=bestD;bestD=d;best=cand;}
    else if(d<secondD)secondD=d;
   }
  }
  // only call it a misspelling when one real word clearly owns it
  String result=best!=null&&bestD<=1.0&&secondD-bestD>=0.25?best:null;
  if(cacheable){
   if(SUSPECT_CACHE.size()>4000)SUSPECT_CACHE.clear();
   SUSPECT_CACHE.put(w,result);
  }
  return result;
 }
 /** Typed letters appear in order inside the candidate (hlelo-style
  *  subsequence), same first letter. Prediction fallback scoring. */
 public static boolean subsequence(String typed,String cand){
  if(typed==null||cand==null||typed.length()<3||cand.length()<=typed.length())return false;
  if(typed.charAt(0)!=cand.charAt(0))return false;
  int j=0;for(int i=0;i<cand.length()&&j<typed.length();i++)
   if(cand.charAt(i)==typed.charAt(j))j++;
  return j==typed.length();
 }
 public static List<String> dedupe(List<String> in,int max){
  List<String> out=new ArrayList<>(Math.max(0,Math.min(max,8)));
  if(in!=null)for(String s:in){
   if(s==null)continue;
   boolean dup=false;
   for(String o:out)if(o.equalsIgnoreCase(s)){dup=true;break;}
   if(!dup)out.add(s);
   if(out.size()>=max)break;
  }
  return out;
 }

 // ---------- dictionary / fixes / common (pure, testable) ----------
 // Frequency-ordered, deduped at class init. Base list first (old
 // order kept so ranking ties behave), then curated everyday + tech
 // vocab, then generated morphological forms at the tail.
 public static final String[] DICTIONARY = buildDictionary();
 public static final Set<String> DICT_SET =
   new HashSet<>(Arrays.asList(DICTIONARY));
 public static final Map<String,String> FIXES = buildFixes();
 public static final Set<String> COMMON = buildCommon();
 private static String[] buildDictionary(){
  LinkedHashSet<String> out=new LinkedHashSet<>();
  String base = "the of and a to in is you that it he was for on are as with his they I at be this have from or one had by word but not what all were we when your can said there use an each which she do how their if will up other about out many then them these so some her would make like him into time has look two more write go see number no way could people my than first water been call who oil its now find long down day did get come made may part over new sound take only little work know place year live me back give most very after thing our just name good sentence man think say great where help through much before line right too mean old any same tell boy follow came want show also around form three small set put end does another large must big even such because turn here why ask went men read need land different home us move try kind hand picture again change off play spell air away animal house point page letter mother answer found study still learn should world high every near add food between own below country plant last school father keep tree never start city earth eye light thought head under story saw left few while along might close something seem next hard open example begin life always those both paper together got group often run hello thanks please yes yeah okay sorry love like good morning night today tomorrow yesterday really gonna wanna gotta dude bro lol lmao nice cool awesome sick fire pink purple keyboard phone android google message text call home work money food hungry tired sleep game play win lose team friend family happy sad angry funny crazy wild sleek phantom drift car garage don't can't won't isn't didn't couldn't shouldn't wouldn't haven't hasn't i'm i've i'll i'd you're you've you'll you'd he's she's it's we're we've we'll they're they've that's what's there's here's let's ain't "
        + "about above across after again against all almost alone along already also although always among another answer any anyone anything around ask asked away back because become been before began behind below between book both brought call came cannot car cat catch caught center certain change city class clear close cold come company complete contain course cover cut dark day decide deep develop different dog door down draw dry during each early earth eat edge enough even ever every example face fact fall family far farm fast father feel feet few field fig file final find fine finger fire first fish five fly follow food foot form found four fraction free friend front full game garden gas gather general get girl give glad glass go gold gone good govern grass great green ground group grow guess gun hair half hand happen happy hard has hat have head hear heart heat heavy held help her here high hill him his history hit hold hole home horse hot hour house how huge human hundred hunt hurry ice idea inch include indicate industry insect instrument interest invent iron island it job join joy jump just keep key kill kind king knew known lady lake land language large last late laugh law lay lead learn leave led left leg length less let letter level lie life lift light like line list listen little live locate log lone long look lost lot love low machine made main major make man many map mark market master matter may me mean measure meet melody member men middle might mile milk mind minute miss modern molecule moment money month moon more morning most mother motion mount mouth move much multiply must my name nation natural near necessary need neighbor never new next night no north note nothing notice noun now number numeral object observe occur ocean of off offer office often oh oil old on once one only open operate opposite or organ original other our out over own oxygen page pair paper paragraph parent park part particular party pass pattern pay people per perhaps period person phrase pick picture piece pitch place plain plan plane planet play please plural poem point poor popular port pose possible pound power practice prepare present press pretty print probable problem process produce product proper property protect prove pull push put quart question quick quiet quite quotient race radio rail rain raise ran range rather reach read ready real reason receive record red region remember repeat reply represent rest result rich ride right ring rise river road rock roll room root rope rose round row rub rule run safe said sail same sand sat save saw say scale school science score sea search season seat second section segment select self sell send sense sent separate serve set settle seven several shall shape share sharp she sheet shell shine ship shoe shop short should shout show side sight sign silent silver similar simple since sing sister sit six size skill skin sleep slip slow small smell smile snow so soft soil soldier solution some son song soon sound south space speak special speed spell spend spot spread spring square stand star state station stay steam steel step stick still stone stood stop store story straight strange stream street string strong student study subject substance subtract success such sudden suffix sugar suggest suit summer sun supply support surface symbol system table tail take talk tall teach team tell temperature ten term test than thank that the their them then there these they thick thin thing think third this those though thought thousand three through throw thus tie time tiny tire to together told tone too took top total touch toward town track trade train travel tree triangle trip trouble truck true try tube turn two type under unit until up us use usual valley value various verb very view village visit voice vowel wait walk wall want war warm wash watch water wave way we wear weather week weight well went were west wet wheel when where which while white who whole whose why wide wife wild will win window wing winter wire wish with woman women wonder wood word work world would write written wrong yard year yellow yes yet you young your you're "
        + "actually literally basically honestly seriously probably definitely maybe really very just like well right okay yeah yes no not never always sometimes often today tonight tomorrow yesterday morning afternoon evening night week weekend month year time day hour minute second phone text message call email app game music video photo picture camera money cash card bank store shop food coffee water beer pizza burger taco breakfast lunch dinner hungry tired sleep awake work job home house room door key car bus train road street city town park beach mountain river lake dog cat bird fish horse animal friend family mom dad sister brother baby kid people person man woman girl boy guy dude bro love happy sad angry mad scared tired sick hurt pain head heart body hand foot eye ear mouth hair face clothes shirt pants shoes hat jacket phone computer keyboard screen battery charger wifi internet password account login user name address number price free cheap expensive good bad great awesome amazing cool nice sweet sick fire lit dope gucci sleek phantom violet pink purple black white red blue green yellow orange "
        + "am an as at be by do go hi if in is it me my no of oh ok on or so to up us we get got let put set run try ask end far few fun guy hot job kid law lot low mad man mom dad new now old one our out own pay say see sit six ten top two use war way who why win add age ago air art bad bag bar bed big bit box boy bus buy cup cut day die "
        + "going getting making taking looking seeing feeling needing saying trying using running bringing coming doing having being working playing watching reading writing driving living loving moving leaving becoming happening following stopping shopping planning hoping dancing closing opening starting waiting talking walking thinking knowing showing giving telling calling helping turning pointing putting sitting standing meeting paying learning changing leading understanding watching following speaking creating allowing adding spending growing opening walking winning teaching offering remembering considering appearing buying serving dying sending building staying falling cutting reaching killing remaining "
        + "things stuff kind sort part place point question problem fact case system program example business issue side head hour game line end member pay law meet city almost include continue later real much provide service important away until power often yet political among ever stand bad lose however almost include continue "
        + "hey bye thanks please sorry hello morning tonight weekend birthday dinner lunch breakfast coffee really actually literally basically honestly seriously probably definitely maybe always sometimes often never ever already still just even also back down over under again once here there where when what which while about after before between through during without within along across behind beyond plus except around among "
        + "yeah yep nope nah gonna wanna gotta kinda sorta dunno lemme gimme gotcha dude bro lol omg wow yay oops hmm huh shh "
        + "sleekboard launcher keyboard phone android google message texting calling gaming drifting garage phantom violet "
        + "bring spelling experience immediately restaurant calendar disappear existence maintenance possession preference rhythm tendency vacuum wherever occasion relevant speech truly believe embarrass accommodate millennium questionnaire government environment knowledge library public language finally basically actually probably usually especially collectible conscious drumming independent liaison noticeable repetition succeed supersede vegetarian vigilance yield harass jewelry judgment maneuver misspell pavilion perseverance playwright pronunciation recommended resistance similar successful tattoo receive address separate definitely friend tomorrow yesterday really happened occurred until within coming writing window hungry problem "+
        "about above across after again against all almost alone along already also although always among another answer any anyone anything around ask asked away back because become been before began behind below between book both brought call came cannot car cat catch caught center certain change city class clear close cold come company complete contain course cover cut dark day decide deep develop different dog door down draw dry during each early earth eat edge enough even ever every example face fact fall family far farm fast father feel feet few field fig file final find fine finger fire first fish five fly follow food foot form found four fraction free friend front full game garden gas gather general get girl give glad glass go gold gone good govern grass great green ground group grow guess gun hair half hand happen happy hard has hat have head hear heart heat heavy held help her here high hill him his history hit hold hole home horse hot hour house how huge human hundred hunt hurry ice idea inch include indicate industry insect instrument interest invent iron island it job join joy jump just keep key kill kind king knew known lady lake land language large last late laugh law lay lead learn leave led left leg length less let letter level lie life lift light like line list listen little live locate log lone long look lost lot love low machine made main major make man many map mark market master matter may me mean measure meet melody member men middle might mile milk mind minute miss modern molecule moment money month moon more morning most mother motion mount mouth move much multiply must my name nation natural near necessary need neighbor never new next night no north note nothing notice noun now number numeral object observe occur ocean of off offer office often oh oil old on once one only open operate opposite or organ original other our out over own oxygen page pair paper paragraph parent park part particular party pass pattern pay people per perhaps period person phrase pick picture piece pitch place plain plan plane planet play please plural poem point poor popular port pose possible pound power practice prepare present press pretty print probable problem process produce product proper property protect prove pull push put quart question quick quiet quite quotient race radio rail rain raise ran range rather reach read ready real reason receive record red region remember repeat reply represent rest result rich ride right ring rise river road rock roll room root rope rose round row rub rule run safe said sail same sand sat save saw say scale school science score sea search season seat second section segment select self sell send sense sent separate serve set settle seven several shall shape share sharp she sheet shell shine ship shoe shop short should shout show side sight sign silent silver similar simple since sing sister sit six size skill skin sleep slip slow small smell smile snow so soft soil soldier solution some son song soon sound south space speak special speed spell spend spot spread spring square stand star state station stay steam steel step stick still stone stood stop store story straight strange stream street string strong student study subject substance subtract success such sudden suffix sugar suggest suit summer sun supply support surface symbol system table tail take talk tall teach team tell temperature ten term test than thank that the their them then there these they thick thin thing think third this those though thought thousand three through throw thus tie time tiny tire to together told tone too took top total touch toward town track trade train travel tree triangle trip trouble truck true try tube turn two type under unit until up us use usual valley value various verb very view village visit voice vowel wait walk wall want war warm wash watch water wave way we wear weather week weight well went were west wet wheel when where which while white who whole whose why wide wife wild will win window wing winter wire wish with woman women wonder wood word work world would write written wrong yard year yellow yes yet you young your youre brother sister mother father friend friends family people person someone anyone everyone nobody somebody anybody everybody something anything everything nothing somewhere anywhere everywhere nowhere somehow anyhow anyway however therefore meanwhile otherwise instead besides finally recently currently probably definitely certainly maybe perhaps almost already always sometimes often never really actually basically literally honestly seriously hopefully luckily unfortunately suddenly immediately eventually finally";
  addWords(out,base);
  addWords(out,"cali sleekboard install update upgrade download upload settings setting version versions correct correction corrections prediction predictions dictionary dictionaries welcome account accounts password passwords username usernames login logout signup register registration profile profiles notification notifications permission permissions privacy security backup backups restore export import delete remove rename search filter filters sort share sharing copy paste clipboard keyboard keyboards typing autocorrect suggestion "
   + "suggestions theme themes wallpaper wallpapers widget widgets launcher launchers browser browsers internet bluetooth battery charging charger chargers screen screens brightness volume silent vibrate vibration ringtone alarm alarms calendar calendars reminder reminders schedule schedules appointment appointments meeting meetings inbox spam trash folder folders file files photo photos gallery playlist playlists song songs artist artists album albums podcast podcasts radio stream streaming "
   + "player players score scores level levels android pixel google samsung iphone apple windows linux software hardware device devices phone phones tablet tablets laptop laptops computer computers network networks server servers website websites online offline website webpage webpages link links button buttons menu menus option options toggle toggles slider sliders picker pickers panel panels toolbar toolbars hub emoji emojis sticker stickers "
   + "gif gifs voice voices mic microphone microphones speaker speakers headphone headphones earbuds camera cameras video videos image images picture pictures text texts message messages email emails mail mails contact contacts call calls calling called caller number numbers address addresses location locations map maps direction directions weather news sport sports music movie movies show shows book books story stories word words "
   + "letter letters language languages english spanish french german question questions answer answers problem problems idea ideas thing things stuff way ways day days week weeks month months year years time times hour hours minute minutes second seconds morning mornings afternoon afternoons evening evenings night nights today tomorrow yesterday weekend weekends birthday birthdays holiday holidays vacation vacations trip trips travel travels "
   + "flight flights hotel hotels restaurant restaurants food foods coffee coffees breakfast breakfasts lunch lunches dinner dinners pizza pizzas burger burgers taco tacos chicken chickens cheese cheeses bread breads milk milks water waters beer beers wine wines home homes house houses apartment apartments room rooms kitchen kitchens bathroom bathrooms bedroom bedrooms door doors window windows key keys car cars bus buses "
   + "train trains bike bikes road roads street streets city cities town towns park parks beach beaches mountain mountains river rivers lake lakes dog dogs cat cats bird birds fish fishes horse horses animal animals friend friends family families mom moms dad dads sister sisters brother brothers baby babies kid kids people person persons man men woman women girl girls boy "
   + "boys guy guys dude dudes love loves happy happiness sad sadness angry anger scared fear fears tired sleep sleeps awake wake wakes sick sickness hurt hurts pain pains head heads heart hearts body bodies hand hands foot feet eye eyes ear ears mouth mouths hair hairs face faces clothes shirt shirts pants shoe shoes hat hats jacket jackets dress dresses "
   + "watch watches ring rings money cash card cards bank banks store stores shop shops price prices free cheap expensive good bad great awesome amazing cool nice sweet sick fire lit dope violet pink purple black white red blue green yellow orange brown gray grey silver gold golden weird strange normal regular special different same other another first second third last "
   + "next previous early late soon now then here there where when why how what which who whom whose this that these those some any no every each either neither both all none one two three four five six seven eight nine ten hundred thousand million please thanks thank sorry hello goodbye bye yes yeah yep nope nah okay ok sure "
   + "maybe probably definitely certainly possibly perhaps almost already always sometimes often never ever still just even also only really actually basically literally honestly seriously hopefully luckily unfortunately suddenly immediately eventually finally recently currently usually especially generally normally finally basically actually probably able about above abroad absent absolute accept access accident account accurate achieve acid acknowledge acquire across act action active "
   + "activity actor actress actual adapt add addition address adjust admire admit adult advance advantage adventure advertise advice advise affair affect afford afraid after afternoon again age agency agenda agent agree ahead aid aim air airline airport alarm album alcohol alive all allow almost alone aloud already also alter always amateur amazing amount analysis ancient anger angle angry animal announce annual "
   + "another answer anticipate anxiety anxious apart apartment apologize apology apparent appeal appear apple application apply appointment appreciate approach appropriate approve april arch area argue arise armed army arrange arrest arrive arrow article artist ashamed ask asleep aspect assess asset assign assist associate assume assure athlete atmosphere attach attack attempt attend attention attitude attract audience author automatic autumn available average avoid "
   + "awake award aware awful background baggage balance ball ban band bank bar barely bargain barrier base basic basket bath battle bay beach beam bean bear beat beautiful become bed beef before begin behave behavior behind belief bell belong below belt bench benefit beside best bet better between beyond bible bid big bike bill bind biological bird birth bit bite blame "
   + "blank blast bleed bless blind block blood blow blue board boat body boil bold bolt bomb bond bone book boost boot border borrow boss bother bottle bottom bounce bound bowl brain branch brave bread break breath breathe breeze brick bride brief bright bring broad broadcast broken brother brown brush bubble budget build bullet bundle burden burn burst bury bus business "
   + "busy butter button buy buyer cable cage cake calculate calendar calm camera camp campaign campus cancel cancer candidate candle canvas cap capital captain capture car carbon card care career careful carpet carry cart case cash cast castle casual cat catch cattle cause cease ceiling celebrate cell center central century certain chain chair challenge chamber champion chance change chapter charge charity "
   + "chart chase cheap check cheese chemical chest chicken chief child choice choose church cigarette circle cite citizen civil claim class classic classify clean clear clerk clever click client climate climb clinic clock close cloth clothes cloud club clue coach coast code coffee coin cold collapse colleague collect college color column combat come comedy comfort command comment commercial commission commit committee "
   + "common communicate community company compare compete complain complete complex component compose computer concentrate concept concern concert conclude condition conduct conference confidence confirm conflict confuse connect conscious consensus consent conserve consider consist constant consult contact contain contemporary content contest context continue contract contrary contrast control convenience conversation convert cook cool cope copy core corn correct cost cottage cotton couch could council "
   + "count county couple course court cousin cover crack craft crash crazy cream create credit crew crime crisis criteria critic crop cross crowd crucial cruel cruise crush cry cultural culture cup cure curious current curtain curve custom customer cut cute cycle daily damage dance danger dare dark data date daughter dawn dead deal dear death debate debt decade decide decision declare "
   + "decline decorate decrease deep deer defeat defend define definitely degree delay deliver demand democracy demonstrate dense deny department depend deposit depression depth deputy derive describe desert design desire desk despite destroy detail detect determine develop device diagram dialogue diamond die diet differ difficult dig digital dimension dinner direct dirt dirty disagree disappear disaster discipline discount discover discuss disease dish dismiss "
   + "display distance distinct distribute district divide doctor document dog doll domain donate door double doubt down dozen draft drag drama draw dream dress drift drink drive driver drop drum dry duck due dull dump during dust duty each eager ear early earn earth ease easily east easy eat economic edge edit education effort egg either elbow elder elect electric element "
   + "elephant elevator elite else elsewhere email embrace emerge emotion employ empty enable encounter end enemy energy engine english enhance enjoy enough ensure enter entire entry environment episode equal equipment error escape especially essay essential establish estate estimate ethics evaluate even evening event every evidence evil exact exam example exceed exchange excite excuse exercise exhibit exist exit expand expect expense experience "
   + "experiment expert explain explode explore export expose express extend extra extreme eye fabric face facility factor fade fail faint fair faith fall false fame family famous fancy fantastic farm fashion fast fat fate father fault favorite fear feather feature february federal fee feed feel fellow female fence festival fetch fever few fiber fiction field fierce fight figure file fill film "
   + "final finance find fine finger finish fire firm first fiscal fish fishing fit fitness fix flag flame flash flat flavor flee flesh flight float flood floor flour flow fluent fly focus fog fold folk follow food fool foot for force foreign forest forget fork form formal format former fortune forward found frame framework free freeze frequency frequent fresh friend frog "
   + "from front frost fruit fuel full fun function fundamental funny furniture furthermore future gain galaxy gallery game gap garage garbage garden garlic gas gate gather gaze gear gender gene general genius genre gentle genuine gesture ghost giant gift gifted girl give glad glance glass global glove glow goal goat god gold golf good government grab grace grade grain grand grant "
   + "grape grasp grass grateful grave gray great green greet grief grin grip grocery ground group grow growth guarantee guard guess guest guide guilty guitar gun guy habit habitat hair half hall hand handle hang happen happy harbor hard harm harvest hat hate have hazard head health healthy hear heart heat heaven heavy heel height helicopter hell hello helmet help helpful "
   + "hence herb here hero herself hesitate hey hidden high highlight highway hill hint hip hire history hit hobby hockey hold hole holiday hollow holy home honest honey honor hope horizon horn horror horse hospital host hotel hour house household however huge human humor hunt hurry hurt husband ice icon idea ideal identify idle ignore ill illegal illness image imagine immediate "
   + "immigrant immune impact implement imply import impose improve incentive incident include income increase indeed index indicate individual industrial industry infant infection inflation influence inform ingredient initial initially injury inner input inquiry insect inside insight insist inspire install instance instant instead instrument insurance intellectual intelligence intend intense interaction interest internal international internet interpret interrupt interval interview introduce invent invest investigate invite "
   + "involve iron island issue item itself jacket jail january japanese jar jazz jeans jet job join joint joke journal journey joy judge juice jump junior jury just keep key kick kid kill kind king kiss knee knife knock know label labor lack ladder lady lake lamp land landscape lane language lap large largely laser last late later laugh laundry law "
   + "lawsuit layer lazy lead leaf league lean learn leather leave lecture left leg legal legend legislation leisure lemon lend length lens less lesson let letter level liberal library license life lift light like limit line link lion lip liquid list listen literally literature little live load loan local locate lock log lonely long loose lose loss lot loud love lovely "
   + "lover low lower luck luggage lunch luxury machine mad magazine magic mail main maintain major make male mall manage manner manufacturer many map march margin marine mark market marriage married mask mass master match material math matter may maybe meal mean meanwhile measure meat mechanism media medical meet member memory mental mention menu mere merely mess metal meter method middle "
   + "might mild milk mill mind mine minimum minor minute miracle mirror miss missile mission mistake mix mode model modest mom moment monitor month mood moon moral more moreover morning most mostly mother motion motor mount mountain mouse mouth move movie much multiple murder muscle museum music must mutual myself mystery myth naked name narrow nation native natural near nearby nearly "
   + "neck need negative negotiate neighbor neighborhood neither nerve nervous nest net network never nevertheless new news newspaper next nice night noble nobody nod noise nomination none nonetheless noodle nor normal north nose notable note nothing notice notion novel now nuclear number nurse nut oak object obligation observation observe obtain obvious occasion occupation occur ocean odd off offer officer official often "
   + "oh oil ok old olympic once one ongoing onion online only onto open operate opinion opponent opportunity oppose option orange order ordinary organ organic organization origin other others ought our ourselves out outcome outer outlet outline output outside oven over overall overcome owe own owner pace pack package page pain paint pair palace palm pan panel panic pant paper parade "
   + "parent park parking part participant particular partly partner party pass passage passenger passion past patch path patient pattern pause pay peace peak peanut peer pen penalty pension people pepper per perfect perform perhaps period permanent permit person personal pet phase phenomenon philosophy phone photo phrase physical piano pick picture pie piece pig pile pilot pin pink pioneer pipe pitch pizza "
   + "place plain plan plane planet plant plastic plate platform play please pleasure plenty plot plus pocket poem poet poetry point pole police policy poll pollution pool poor pop popular population porch port portion pose position positive possess possibility post pot potato potential pound pour poverty powder power practical praise pray precisely predict prefer pregnancy premise preparation presence present president press "
   + "pressure pretend pretty prevent previous price pride priest primarily prime principal print prior prison privacy private prize probably problem procedure proceed process produce profession professor profile profit program progress project promise prompt proof proper property proposal prospect protect proud prove provide psychology public publication publish publisher pull punishment pupil purchase pure purpose pursue push put qualify quality quarter queen question "
   + "quick quiet quit quite quote race radical radio rail rain raise range rank rapid rare rate rather ratio raw reach react read ready real realm rear reason rebel recall receive recent recipe recognition recognize recommend record recover recycle reduce refer reflect reform refrigerator refuse regard region register regular regulate reinforce reject relate relation relative relax release relevant relief rely remain "
   + "remark remember remind remote remove rent repair repeat replace reply report represent republic request require rescue research resemble reservation resident resist resolution resolve resort resource respect respond response responsibility rest restaurant restore restriction result resume retain retire return reveal revenue review reward rice rich rid ride rifle right rigid ring riot rise risk rival river road roast robot rock rocket "
   + "role roll romantic roof rookie room root rope rose rough round route routine row rub rude rule rumor run rural rush sad safe sail salad salary sale salt same sample sanction sand satisfaction sauce save saving say scale scan scared scenario scene schedule scheme scholar school science scope score scratch screen script sea search season seat second secret section sector "
   + "secure see seed seek seem segment seize select self sell seminar senate send senior sense sensitive sentence separate sequence series serious serve service session set setting settle seven several severe sew sex shade shadow shake shall shame shape share sharp sheep sheet shelf shell sheriff shift shine ship shirt shock shoe shoot shop shore short shot should shoulder shout show "
   + "shower shut shy sick side sigh sight sign signal significance significant silence silent silk silly silver similar simple simply sin since sing singer single sink sir sister site situation six size ski skill skin skirt sky slave sleep slice slide slight slim slip slope slow small smart smell smile smoke smooth snake snap snow so soap soccer social society sock "
   + "sodium soft software soil solar soldier solid solution solve some son song soon sophisticated sorry sort soul sound soup source south space spare speak special species specific speech speed spend sphere spill spin spirit split spokesman sponsor spoon sport spot spring square squeeze stability stable staff stage stair stake stand star stare start state statement station status stay steady steal "
   + "steam steel steep stem step stick still stir stock stomach stone stop storage store storm story stove straight strange strategic stream street strength stress stretch strict strike string strip stroke strong structure student studio study stuff stupid style subject submit substance succeed such sudden suffer sugar suggest suicide suit summer super supermarket supply support suppose supreme sure surface surgery surprise "
   + "surround survey survive suspect sustain swear sweat sweep sweet swim swing switch symbol symptom system table tactic tail take tale talent talk tall tank tap tape target task taste tax taxi tea teach team tear technical technique technology teen telephone telescope tell temperature temporary ten tend tennis tension tent term terrible territory test text than thank theater their theme theory "
   + "therapy therefore thick thief thin thing think third thorough those though thought thousand threat three throat through throw thus ticket tide tie tight tile till timber time tin tiny tip tire title tobacco today toe together tomato tomorrow tone tongue tonight too tool tooth top topic toss total touch tough tour toward towel tower town toy trace track trade tradition "
   + "traffic trail train transfer transform translate transport travel tray treat treaty tree trend trial tribe trick trigger trip troop trouble truck true truly trunk trust truth try tube tune tunnel turkey turn tv twelve twenty twice twin two type typical ugly ultimate unable uncle under undergo uniform union unique unit united universe unknown unless unlike unlikely until unusual up upon "
   + "upper upset urban urge us use used useful user usual utility vacation valley valuable value van various vary vast vegetable vehicle vendor venture version versus very vessel veteran via victim victory video view village violate violence violent virtual virus visible vision visit visual vital vitamin vocal voice volume volunteer vote voter vs vulnerable wage wait wake walk wall wander want "
   + "war warm warn wash waste watch water wave way weak wealth weapon wear weather weave wedding week weekend weigh weird welcome welfare well west wet what whatever wheat wheel when whenever where whereas whether which while whisper white who whole whom whose why wide wife wild will win wind window wine wing winner winter wipe wire wisdom wise wish with "
   + "withdraw within without witness wolf woman wonder wood wooden word work worker world worried worry worth would wound wrap wrist write writer wrong yard yeah year yell yellow yes yesterday yet yield you young your yours yourself youth zone ");
  // morphological forms of common bases: install -> installs /
  // installed / installing, setting -> settings, happy -> happily...
  String verbs="install update upgrade download upload delete remove rename search filter share copy paste type correct predict suggest welcome login register charge stream play watch read write drive live love move leave become happen follow stop shop plan hope dance close open start wait talk walk think know show give tell call help turn point put sit stand meet pay learn change lead understand speak create allow add spend grow win teach offer remember consider appear buy serve die send build stay fall cut reach kill remain bring get make take look see feel need say try use run come do have be work bring check fix clean clear save load send receive reply forward attach print scan record edit draw paint sing listen laugh smile cry sleep wake eat drink cook clean wash brush drive ride fly swim jump climb push pull carry throw catch kick hit throw break build repair paint cover fill empty lock unlock knock ring answer ask question explain describe decide choose prepare practice study teach learn forget remember believe hope wish want like hate prefer enjoy finish begin continue repeat improve increase decrease reduce produce protect prevent support provide include contain consist depend belong matter happen occur exist seem appear remain become grow turn stay keep hold let set put end mean follow watch read speak allow add spend win offer grow open walk teach offer remember love consider appear buy wait serve die send expect build stay fall cut reach kill remain suggest raise pass sell require report decide pull return explain hope develop carry break receive agree support hit produce eat cover catch draw choose cause point listen realize place close talk drive check test change visit send build stay fall reach kill remain";
  for(String v:verbs.split(" ")){
   if(v.length()<2)continue;
   out.add(v);
   out.add(v.endsWith("s")||v.endsWith("x")||v.endsWith("ch")||v.endsWith("sh")?v+"es":v.endsWith("y")&&v.length()>2&&!isVowel(v.charAt(v.length()-2))?v.substring(0,v.length()-1)+"ies":v+"s");
   out.add(v.endsWith("e")?v+"d":doubleLast(v)?v+v.charAt(v.length()-1)+"ed":v+"ed");
   out.add(v.endsWith("ie")?v.substring(0,v.length()-2)+"ying":v.endsWith("e")&&!v.endsWith("ee")?v.substring(0,v.length()-1)+"ing":doubleLast(v)?v+v.charAt(v.length()-1)+"ing":v+"ing");
  }
  String nouns="setting version account password username profile notification permission folder file photo video message email contact address number price theme wallpaper widget launcher browser device phone tablet laptop computer network server website button menu option toggle slider panel toolbar keyboard suggestion correction prediction dictionary welcome update install download upload backup restore export import search filter share copy paste clipboard emoji sticker voice camera image picture text word letter language question answer problem idea thing stuff morning afternoon evening night weekend birthday holiday vacation trip flight hotel restaurant breakfast lunch dinner kitchen bathroom bedroom window jacket dress watch ring store shop bank card game player score level song artist album podcast movie story book school student teacher doctor friend family sister brother baby kid people person girl boy guy home house apartment room door key car bus train bike road street city town park beach mountain river lake dog cat bird horse animal head heart body hand foot eye ear mouth hair face shirt pants shoe hat";
  for(String n:nouns.split(" ")){
   out.add(n);
   out.add(n.endsWith("s")||n.endsWith("x")||n.endsWith("ch")||n.endsWith("sh")?n+"es":n.endsWith("y")&&n.length()>2&&!isVowel(n.charAt(n.length()-2))?n.substring(0,n.length()-1)+"ies":n+"s");
  }
  String adjs="happy sad angry tired hungry ready easy hard fast slow quick quiet loud bright dark clean dirty safe dangerous careful quick slow happy pretty funny crazy wild sleek phantom violet pink purple weird strange normal regular special different important possible necessary available public private personal local national general specific certain similar recent current previous early late young old new good bad great awesome amazing cool nice sweet cheap expensive free busy empty full open closed ready able unable sure sorry glad afraid aware proud shy brave polite rude kind friendly lonely lovely silly serious honest simple single double";
  for(String a:adjs.split(" ")){
   out.add(a);
   out.add(a.endsWith("y")&&a.length()>2&&!isVowel(a.charAt(a.length()-2))?a.substring(0,a.length()-1)+"ily":a.endsWith("le")?a.substring(0,a.length()-1)+"y":a+"ly");
   out.add(a+"ness");
  }
  // Long everyday words: correction can only fix toward a word the
  // dictionary knows, and these were missing (installation,
  // congratulations, relationship...). Plurals/ly forms generated.
  String longWords="installation congratulations separately embarrassing friendship relationship interesting wonderful supposedly absolutely forgotten hopeful careful hopefully beautiful everything something together important different understand remembering notification notifications autocorrect keyboard settings prediction dictionary environment government experience immediately necessary successful restaurant pronunciation recommended maintenance knowledge basically actually probably especially definitely unfortunately separately occasion accommodate questionnaire similar vegetarian wherever tomorrow yesterday calendar believe achieve liaison possession referring repetition vacuum writing language library finally really weird because friend people welcome message install update download account password username profile permission wallpaper launcher browser computer network website toolbar suggestion correction birthday holiday vacation breakfast kitchen bathroom apartment student teacher doctor sister brother family morning evening weekend afternoon somebody everybody nobody anybody somewhere everywhere anywhere nowhere however whatever whenever wherever whoever therefore otherwise meanwhile instead besides finally recently probably certainly definitely absolutely completely totally really actually basically literally honestly seriously hopefully luckily unfortunately fortunately suddenly quickly slowly carefully easily happily sadly angry hungry tired ready sorry please thanks hello congrats awesome amazing wonderful beautiful terrible horrible fantastic incredible unbelievable impossible possible necessary important different difficult easy simple strong weak happy sad funny serious careful dangerous safe sorry glad afraid proud brave polite kind friendly lovely lonely silly honest single double married available public private personal local national general specific certain similar recent current previous serious special regular normal formal casual official legal illegal medical mental physical social political economic historical cultural natural human animal plant water fire earth air wind rain snow storm thunder lightning rainbow sunshine moonlight starlight daylight midnight tonight tomorrow yesterday weekend weekday holiday birthday anniversary celebration graduation wedding funeral hospital pharmacy medicine doctor nurse patient health disease illness injury accident emergency police officer teacher student principal school college university library museum theater cinema restaurant grocery supermarket shopping clothing fashion jewelry furniture kitchen bathroom bedroom living dining garden garage basement upstairs downstairs neighbor neighborhood community city town village country state nation world planet universe galaxy ocean river lake mountain forest desert island beach coast valley bridge tunnel highway street avenue boulevard airport station terminal platform ticket passport luggage baggage journey travel vacation adventure experience memory remember forget understand believe imagine realize recognize remember describe explain discuss decide choose prefer suggest recommend complain apologize introduce invite celebrate congratulate appreciate respect admire enjoy prefer hate love like want need hope wish expect promise agree disagree argue discuss explain describe mention remind warn advise suggest offer refuse accept receive send bring take carry catch throw kick hit push pull open close start finish begin continue stop wait stay leave arrive return enter exit cross climb jump run walk swim fly drive ride travel visit meet talk speak listen hear see look watch feel smell taste touch think know learn teach study read write draw sing dance play work rest sleep wake dream laugh cry smile shout whisper scream";
  for(String w:longWords.split(" "))out.add(w);
  // Slang + everyday words people actually type. Missing here meant
  // autocorrect rewrote them (bruh->brush, ight->night, yeet->yet,
  // martinez->marine, meds->mess). In the dictionary = never touched.
  addWords(out,"bruh ight yeet finna lowkey highkey deadass viper discord "
   +"spotify martinez glasses meds wtf pics info prob def fav thru tho "
   +"wya hbu wyd fyi eta smh idk ngl rn fr pls plz thx msg appt addr "
   +"gud bet cap bussin rizz gyatt skibidi sigma ohio fanum aura mewing "
   +"looksmaxxing mogging copium hopium malding seething coping ratio "
   +"based cringe mid sus vent imposter crewmate amongus fortnite minecraft "
   +"roblox valorant apex codm warzone zombies multiplayer respawn loadout "
   +"drift drifting rc servo camber toe caster ackerman understeer oversteer "
   +"chassis sakura specr yokomo mst overdose reved rdx fxx grk lp86 "
   +"ebt medi-cal optometry rubicon clipper bart amtrak concord pleasant "
   +"pacheco alhambra monument viking sunvalley safeway walmart target "
   +"domino petco autozone oreilly ross macys journeys tillys ace "
   +"verizon metro visible mint tmobile att esim imei porting carrier "
   +"rooted magisk module modules zygisk lsposed rom lineage resurrection "
   +"pixel oriole bootloader fastboot recovery twrp orangefox kernel "
   +"github discord reddit youtube twitch instagram tiktok snapchat "
   +"gmail proton outlook icloud drive photos calendar contacts "
   +"wifi bluetooth hotspot vpn dns proxy server vps domain hosting "
   +"apk apks installer hub launcher keyboard autocorrect lag laggy "
   +"glitch glitchy buggy crash crashes crashing freeze freezes frozen "
   +"brick bricked bootloop reboot reboots restart restarts update updates "
   +"install installs installing uninstall download downloads uploading "
   +"notification notifications vibrate vibration haptic haptics "
   +"wallpaper wallpapers theme themes violet purple pink black "
   +"amoled oled lcd refresh hz fps ping latency bandwidth "
   +"dog dogs puppy puppies akita phantom service harness leash "
   +"rent landlord housing shelter homeless tent encampment "
   +"ssi disability benefits snap calfresh medi cal insurance "
   +"prescription prescriptions refill refills pharmacy vyvanse "
   +"anxiety depression therapy therapist counselor psychiatrist "
   +"yeah yep nope nah huh bruh bro dude man guys yall gonna wanna "
   +"gotta kinda sorta dunno lemme gimme gotcha congrats thanks "
   +"please sorry hello hey hi bye okay ok cool nice awesome sick "
   +"fire lit dope fresh clean dirty trash garbage junk crap damn "
   +"hell shit fuck fucking fucked bitch ass dick pussy nigga niggas");
  return out.toArray(new String[0]);
 }
 private static boolean isVowel(char c){return "aeiou".indexOf(c)>=0;}
 private static boolean doubleLast(String v){
  int n=v.length();
  return n>=3&&n<=5&&!isVowel(v.charAt(n-1))&&isVowel(v.charAt(n-2))
    &&!isVowel(v.charAt(n-3))&&"wxy".indexOf(v.charAt(n-1))<0;
 }
 private static void addWords(LinkedHashSet<String> out,String words){
  if(words==null)return;
  for(String w:words.split("\\s+")){
   String lw=w.trim().toLowerCase(Locale.US);
   if(!lw.isEmpty())out.add(lw);
  }
 }
 private static Map<String,String> buildFixes(){
  Map<String,String> FIXES=new HashMap<>();
          String[][] f = {
            {"teh","the"},{"recieve","receive"},{"adress","address"},{"seperate","separate"},
            {"definately","definitely"},{"alot","a lot"},{"cant","can't"},{"dont","don't"},
            {"wont","won't"},{"isnt","isn't"},{"didnt","didn't"},{"couldnt","couldn't"},
            {"shouldnt","shouldn't"},{"wouldnt","wouldn't"},{"havent","haven't"},{"hasnt","hasn't"},
            {"im","I'm"},{"ive","I've"},{"thats","that's"},{"whats","what's"},{"lets","let's"},
            {"youre","you're"},{"theyre","they're"},{"weve","we've"},{"becuase","because"},{"becausee","because"},{"freind","friend"},
            {"frined","friend"},{"tomorow","tomorrow"},{"tommorow","tomorrow"},{"yesturday","yesterday"},
            {"realy","really"},{"verry","very"},{"happend","happened"},{"occured","occurred"},
            {"untill","until"},{"withing","within"},{"goverment","government"},{"enviroment","environment"},
            {"knowlege","knowledge"},{"libary","library"},{"publich","public"},{"comming","coming"},
            {"writting","writing"},{"langage","language"},{"experiance","experience"},{"finaly","finally"},
            {"basicly","basically"},{"actualy","actually"},{"probaly","probably"},{"usualy","usually"},
            {"especialy","especially"},{"immediatly","immediately"},{"neccessary","necessary"},
            {"accomodate","accommodate"},{"embarass","embarrass"},{"millenium","millennium"},
            {"questionaire","questionnaire"},{"restaraunt","restaurant"},{"tommorrow","tomorrow"},
            {"wich","which"},{"thier","their"},{"theree","there"},{"aboutt","about"},{"peopel","people"},
            {"littel","little"},{"goood","good"},{"gud","good"},{"tmrw","tomorrow"},{"todays","today's"},{"tonites","tonight's"},
            {"wierd","weird"},{"seige","siege"},{"peice","piece"},{"acheive","achieve"},
            {"beleive","believe"},{"calender","calendar"},{"cemetary","cemetery"},{"changable","changeable"},
            {"collectable","collectible"},{"concious","conscious"},{"dissapear","disappear"},
            {"druming","drumming"},{"existance","existence"},{"independant","independent"},
            {"liason","liaison"},{"maintainance","maintenance"},{"noticable","noticeable"},
            {"posession","possession"},{"preferance","preference"},{"refering","referring"},
            {"rember","remember"},{"remeber","remember"},{"repitition","repetition"},
            {"rythm","rhythm"},{"sucess","success"},{"supercede","supersede"},{"tendancy","tendency"},
            {"vaccum","vacuum"},{"vegeterian","vegetarian"},{"vigilence","vigilance"},
            {"whereever","wherever"},{"writen","written"},{"yeild","yield"},{"harrass","harass"},
            {"jewlery","jewelry"},{"judgement","judgment"},
            {"manoeuver","maneuver"},{"mispell","misspell"},{"neigbor","neighbor"},
            {"occassion","occasion"},{"pavillion","pavilion"},{"perseverence","perseverance"},
            {"playright","playwright"},{"pronounciation","pronunciation"},{"reccomended","recommended"},
            {"relevent","relevant"},{"resistence","resistance"},{"sieze","seize"},{"similiar","similar"},
            {"speach","speech"},{"succesful","successful"},{"tatoo","tattoo"},{"truely","truly"},
            {"vaccuum","vacuum"},{"withh","with"},{"workign","working"},{"comign","coming"},
            {"goign","going"},{"doign","doing"},{"makign","making"},{"takign","taking"},
            {"geting","getting"},{"puting","putting"},{"runing","running"},{"stoping","stopping"},
            {"planing","planning"},{"shoping","shopping"},{"hopingg","hoping"},{"loveing","loving"},
            {"liveing","living"},{"moveing","moving"},{"useing","using"},{"closeing","closing"},
            {"danceing","dancing"},{"writeing","writing"},{"driveing","driving"},{"comeing","coming"},
            {"becomeing","becoming"},{"leaveing","leaving"},{"giveing","giving"},{"haveing","having"}
        };
        for (String[] e : f) FIXES.put(e[0], e[1]);
  String[][] extra={
   {"becuse","because"},
   {"helo","hello"},{"sory","sorry"},{"thnaks","thanks"},
   {"pleese","please"},{"welcom","welcome"},{"mesage","message"},
   {"keybord","keyboard"},{"instal","install"},{"updte","update"}
  };
  for(String[] e:extra)FIXES.put(e[0],e[1]);
  return FIXES;
 }
 private static Set<String> buildCommon(){
  Set<String> s=new HashSet<>(Arrays.asList(        "thanks","hello","please","sorry","tomorrow","tonight","weekend","birthday",
        "problem","probably","definitely","really","actually","basically","literally",
        "honestly","seriously","morning","night","phone","message","keyboard","friend",
        "family","happy","love","good","great","awesome","money","coffee","food",
        "home","work","game","music","video","picture","people","thing","things",
        "stuff","window","hungry","tired","sleep","sleek","phantom","drift","garage",
        "pink","purple","welcome","because","going","getting","making","looking",
        "feeling","needing","saying","trying","using","running","bringing","coming",
        "doing","having","being","working","playing","watching","reading","writing"));
  s.addAll(Arrays.asList("install","update","settings","version",
   "correct","prediction","dictionary","welcome","download","upload",
   "account","password","email","message","keyboard","hello","thanks",
   "please","sorry","money","hungry","really","happened","writing",
   "finally","friend","tomorrow","because","people","weird","going",
   "making","reading","trying","cali","phantom","sleek","home","work",
   "phone","today","tonight","morning","night","love","good","great"));
  return s;
 }
 /** One ranked correction candidate with its raw distance + score. */
 public static final class Candidate{
  public final String word;public final double dist,score;
  public final boolean common,context;
  Candidate(String w,double d,double s,boolean c,boolean x){
   word=w;dist=d;score=s;common=c;context=x;}
  public String toString(){return word+"(d="+dist+",s="+score+")";}
 }
 /** First-letter slips are rare; penalize unless the first two
  *  letters are simply transposed (hte -> the stays cheap). */
 public static double firstLetterPenalty(String typed,String cand){
  if(typed==null||cand==null||typed.isEmpty()||cand.isEmpty())return 0;
  if(typed.charAt(0)==cand.charAt(0))return 0;
  if(typed.length()>1&&cand.length()>1
    &&typed.charAt(0)==cand.charAt(1)&&typed.charAt(1)==cand.charAt(0))
   return 0;
  return 0.45;
 }
 // Gboard-style length classes: short words get almost no rope,
 // medium words one clear slip, long words two slips with margin.
 public static int wordClass(String w){int n=w==null?0:w.length();
  return n<=3?0:n<=6?1:2;}
 // Personal dictionary shortcuts: "omw=on my way" lines, no ';'.
 public static Map<String,String> parseShortcuts(String raw){
  Map<String,String> out=new LinkedHashMap<>();
  if(raw==null)return out;
  for(String line:raw.split("\n")){int eq=line.indexOf('=');
   if(eq<=0)continue;String k=line.substring(0,eq).trim().toLowerCase(Locale.US);
   String v=line.substring(eq+1).trim();
   if(k.matches("[a-z0-9_-]{1,24}")&&!v.isEmpty()&&v.length()<=200)out.put(k,v);}
  return out;}
 public static String serializeShortcuts(Map<String,String> m){
  StringBuilder b=new StringBuilder();
  if(m!=null)for(Map.Entry<String,String> e:m.entrySet()){
   if(b.length()>0)b.append("\n");b.append(e.getKey()).append('=').append(e.getValue());}
  return b.toString();}
 // Top next words for a "a>b" trigram / "a" bigram prefix in count map.
 public static List<String> topNext(Map<String,Integer> counts,String prefix,int max){
  List<String> out=new ArrayList<>();if(counts==null||prefix==null)return out;
  String p=prefix+">";String[] best=new String[max];int[] bn=new int[max];
  Arrays.fill(bn,-1);
  for(Map.Entry<String,Integer> e:counts.entrySet()){String k=e.getKey();
   if(!k.startsWith(p))continue;String w=k.substring(p.length());
   if(w.isEmpty()||w.contains(">"))continue;int n=e.getValue();
   if(n<=bn[max-1])continue;int slot=0;while(slot<max-1&&n<=bn[slot])slot++;
   for(int i=max-1;i>slot;i--){best[i]=best[i-1];bn[i]=bn[i-1];}
   best[slot]=w;bn[slot]=n;}
  for(String w:best)if(w!=null)out.add(w);return out;}
 // Gboard strip order: typed word | autocorrect (center) | alt.
 public static List<String> gboardStrip(String typed,String fix,
   List<String> completions,List<String> corrections,int max){
  List<String> out=new ArrayList<>();
  if(typed!=null&&!typed.isEmpty())out.add(typed);
  if(fix!=null&&!out.contains(fix))out.add(fix);
  if(completions!=null)for(String w:completions)
   if(out.size()<max&&!out.contains(w))out.add(w);
  if(corrections!=null)for(String w:corrections)
   if(out.size()<max&&!out.contains(w))out.add(w);
  return out.size()>max?out.subList(0,max):out;}
 public static double correctionCap(int len){
  return len<=3?1.0:len<=4?1.1:len<=6?1.7:len<=8?2.2:2.6;
 }
 private static final Map<Integer,List<Integer>> dictBuckets=new HashMap<>();
 private static synchronized List<Integer> dictIndicesNearLength(int len,int diff){
  int key=len*10+diff;
  List<Integer> hit=dictBuckets.get(key);
  if(hit!=null)return hit;
  List<Integer> out=new ArrayList<>();
  for(int i=0;i<DICTIONARY.length;i++)
   if(Math.abs(DICTIONARY[i].length()-len)<=diff)out.add(i);
  dictBuckets.put(key,out);
  return out;
 }
 /** Ranked corrections, pure. userCounts/learnedWeights may be null;
  *  learnedNext/nextWords are context sets for the previous word;
  *  expansion is a shorthand expansion already resolved by caller. */
 public static List<Candidate> rankedCorrections(String w,
   Map<String,Integer> userCounts,Map<String,Long> learnedAt,long now,
   Set<String> blocked,Set<String> learnedNext,Set<String> nextWords,
   String expansion,String suppress){
  // Weights computed only for candidates that pass the filters,
  // not for every learned word on every keystroke.
  return rankedCorrectionsInner(w,userCounts,null,learnedAt,now,
   blocked,learnedNext,nextWords,expansion,suppress);
 }
 public static List<Candidate> rankedCorrections(String w,
   Map<String,Integer> userCounts,Map<String,Double> learnedWeights,
   Set<String> blocked,Set<String> learnedNext,Set<String> nextWords,
   String expansion,String suppress){
  return rankedCorrectionsInner(w,userCounts,learnedWeights,null,0,
   blocked,learnedNext,nextWords,expansion,suppress);
 }
 private static List<Candidate> rankedCorrectionsInner(String w,
   Map<String,Integer> userCounts,Map<String,Double> learnedWeights,
   Map<String,Long> learnedAt,long now,
   Set<String> blocked,Set<String> learnedNext,Set<String> nextWords,
   String expansion,String suppress){
  List<Candidate> out=new ArrayList<>();
  if(w==null)return out;
  String lw=w.toLowerCase(Locale.US).replace('\u2019','\'');
  if(lw.isEmpty()||!isWordChars(lw)||lw.equals(suppress)
    ||protectedToken(w)||(blocked!=null&&blocked.contains(lw)))return out;
  Integer mine=userCounts==null?null:userCounts.get(lw);
  if(mine!=null&&mine>=90)return out;
  if(expansion!=null){
   if(blocked==null||!blocked.contains(lw+">"+expansion.toLowerCase(Locale.US)))
    out.add(new Candidate(expansion,0,-1,COMMON.contains(expansion),false));
   return out;
  }
  String fix=FIXES.get(lw);
  if(fix!=null){
   if(blocked==null||!blocked.contains(lw+">"+fix.toLowerCase(Locale.US)))
    out.add(new Candidate(fix,weightedDist(lw,fix.toLowerCase(Locale.US)),-1,
      COMMON.contains(fix),false));
   return out;
  }
  if(lw.length()<2||DICT_SET.contains(lw))return out;
  if(mine!=null&&mine>=2&&likelyMisspelling(lw,mine,DICT_SET,FIXES)==null)
   return out;
  if(lw.contains("'"))return out;
  double cap=correctionCap(lw.length());
  int maxLenDiff=lw.length()>=9?3:2;
  List<Candidate> scored=new ArrayList<>();
  for(int i:dictIndicesNearLength(lw.length(),maxLenDiff)){
   String cand=DICTIONARY[i];
   if(cand.length()<3||cand.contains("'"))continue;
   double d=weightedDistCapped(lw,cand,cap);
   if(d>cap)continue;
   boolean ctx=learnedNext!=null&&learnedNext.contains(cand);
   boolean nxt=nextWords!=null&&nextWords.contains(cand);
   double score=d+firstLetterPenalty(lw,cand)+Math.log1p(i)/40.0
     +(lw.length()>=7?Math.abs(cand.length()-lw.length())*0.25:0)
     +(lw.startsWith(cand)?-0.3:0)
     +(ctx?-0.8:nxt?-0.5:0)+(COMMON.contains(cand)?-0.108:0);
   scored.add(new Candidate(cand,d,score,COMMON.contains(cand),ctx||nxt));
  }
  if(userCounts!=null)for(Map.Entry<String,Integer> e:userCounts.entrySet()){
   String cand=e.getKey();
   // Cheap rejects first: likelyMisspelling used to run (full dict
   // scan) for every learned word before the length check.
   if(cand.length()<3||cand.contains("'")
     ||Math.abs(cand.length()-lw.length())>maxLenDiff
     ||DICT_SET.contains(cand)
     ||likelyMisspelling(cand,e.getValue(),DICT_SET,FIXES)!=null)continue;
   double d=weightedDistCapped(lw,cand,cap);
   if(d>cap)continue;
   boolean ctx=learnedNext!=null&&learnedNext.contains(cand);
   boolean nxt=nextWords!=null&&nextWords.contains(cand);
   double lwgt=learnedWeights!=null
     ?(learnedWeights.containsKey(cand)?learnedWeights.get(cand):0)
     :learnedAt!=null?learnedWeight(e.getValue(),
        learnedAt.containsKey(cand)?learnedAt.get(cand):0,now):0;
   double score=d+firstLetterPenalty(lw,cand)-lwgt*0.7
     +(ctx?-0.8:nxt?-0.5:0);
   scored.add(new Candidate(cand,d,score,false,ctx||nxt));
  }
  Collections.sort(scored,(a,b)->Double.compare(a.score,b.score));
  for(Candidate c:scored){
   if(blocked!=null&&blocked.contains(lw+">"+c.word.toLowerCase(Locale.US)))
    continue;
   boolean dup=false;
   for(Candidate o:out)if(o.word.equalsIgnoreCase(c.word)){dup=true;break;}
   if(!dup)out.add(c);
   if(out.size()>=3)break;
  }
  return out;
 }
 /** Confidence on ranked score margin + absolute distance, not raw
  *  distance alone: frequency/common/context already shaped the
  *  ranking, so a common word at d=1.0 with a clear score lead is a
  *  safe fix even when a rare neighbor is raw-distance close.
  *  strength: 0 gentle, 1 default, 2 strong. */
 public static boolean correctionConfident(String w,
   List<Candidate> cands,boolean knownFix,int strength){
  if(cands==null||cands.isEmpty())return false;
  if(knownFix)return true;
  String lw=w==null?"":w.toLowerCase(Locale.US);
  int len=lw.length();
  if(len<3)return false;
  Candidate best=cands.get(0);
  double d=best.dist;
  double margin=cands.size()>1?cands.get(1).score-best.score:99;
  int st=Math.max(0,Math.min(2,strength));
  double marginAdj=st==0?0.25:st==2?-0.08:0;
  double capAdj=st==0?-0.15:st==2?0.15:0;
  // No common/context margin bypass: that rewrote any slang word
  // sitting one edit from a common word (bruh->brush, ight->night)
  // no matter how close the runner-up was. Margin or nothing.
  if(cands.size()==1)return d<=1.05+capAdj
   ||(len>=9&&d<=2.05+capAdj
     &&Math.abs(best.word.length()-len)<=1);
  if(d<=0.62+capAdj)return margin>=0.05+marginAdj;
  if(d<=1.0+capAdj&&len>=4)
   return margin>=0.12+marginAdj
    ||((best.common||best.context)&&margin>=0.05+marginAdj);
  if(d<=1.35+capAdj&&len>=5)return margin>=0.30+marginAdj;
  if(d<=1.7+capAdj&&len>=6)return margin>=0.45+marginAdj;
  // Long words carry more signal: one clear leader at moderate
  // distance is a safe fix (rembering -> remembering, d=2).
  double distMargin=cands.size()>1?cands.get(1).dist-d:99;
  if(len>=8&&d<=2.05+capAdj)
   return (margin>=0.30+marginAdj||distMargin>=0.5)
    &&Math.abs(best.word.length()-len)<=2;
  if(len>=7&&d<=1.35+capAdj)return margin>=0.10+marginAdj;
  if(d<=2.2+capAdj&&len>=8)return margin>=0.60+marginAdj;
  return false;
 }
 /** Capitalized name typed mid-sentence: Cali, Phantom, Martinez.
  *  Checked against the field BEFORE any correction decision. */
 public static boolean isCapitalizedName(String typed,
   boolean sentenceStart,boolean inDict){
  if(typed==null||typed.length()<3||sentenceStart||inDict)return false;
  if(!Character.isUpperCase(typed.charAt(0)))return false;
  for(int i=1;i<typed.length();i++)
   if(!Character.isLowerCase(typed.charAt(i))&&typed.charAt(i)!='\'')
    return false;
  return true;
 }
 // ---------- saved emails (on-device only) ----------
 public static boolean isEmail(String s){
  if(s==null)return false;
  String e=s.trim().toLowerCase(Locale.US);
  if(e.length()<5||e.length()>254)return false;
  int at=e.indexOf('@');
  if(at<=0||at!=e.lastIndexOf('@')||at>=e.length()-3)return false;
  String local=e.substring(0,at),domain=e.substring(at+1);
  if(!local.matches("[a-z0-9._%+\\-]+")||local.startsWith(".")
    ||local.endsWith(".")||local.contains(".."))return false;
  if(!domain.matches("[a-z0-9.\\-]+")||domain.startsWith(".")
    ||domain.startsWith("-")||domain.contains(".."))return false;
  int dot=domain.lastIndexOf('.');
  if(dot<=0||dot>=domain.length()-2)return false;
  return domain.substring(dot+1).matches("[a-z]{2,}");
 }
 public static List<String> extractEmails(String text){
  List<String> out=new ArrayList<>();
  if(text==null)return out;
  for(String tok:text.split("[^A-Za-z0-9._%+\\-@]+")){
   String e=tok.trim().toLowerCase(Locale.US);
   while(e.endsWith("."))e=e.substring(0,e.length()-1);
   if(isEmail(e)&&!out.contains(e))out.add(e);
  }
  return out;
 }
 /** Email-ish fragment immediately before the cursor, or "". */
 public static String emailFragment(String beforeCursor){
  if(beforeCursor==null)return "";
  int i=beforeCursor.length();
  while(i>0){
   char c=beforeCursor.charAt(i-1);
   if(Character.isLetterOrDigit(c)||"._%+-@".indexOf(c)>=0)i--;
   else break;
  }
  String frag=beforeCursor.substring(i);
  return frag.contains("@")||frag.length()>=2?frag:"";
 }
 public static final class EmailEntry{
  public final String email;public final int count;public final long last;
  EmailEntry(String e,int c,long l){email=e;count=c;last=l;}
 }
 /** Parse "email:count:lastMillis,..." deduping case-insensitively,
  *  keeping the highest count / newest stamp. */
 public static List<EmailEntry> parseEmails(String raw){
  Map<String,EmailEntry> m=new LinkedHashMap<>();
  if(raw!=null&&!raw.isEmpty())for(String part:raw.split(",")){
   String[] f=part.split(":");
   if(f.length<3)continue;
   String e=f[0].trim().toLowerCase(Locale.US);
   if(!isEmail(e))continue;
   int count;long last;
   try{count=Integer.parseInt(f[1]);last=Long.parseLong(f[2]);}
   catch(Exception ex){continue;}
   EmailEntry old=m.get(e);
   if(old==null||count>old.count||last>old.last)
    m.put(e,new EmailEntry(e,Math.max(count,old==null?0:old.count),
      Math.max(last,old==null?0:old.last)));
  }
  return new ArrayList<>(m.values());
 }
 public static String serializeEmails(List<EmailEntry> entries){
  StringBuilder sb=new StringBuilder();
  if(entries!=null)for(EmailEntry e:entries){
   if(sb.length()>0)sb.append(',');
   sb.append(e.email).append(':').append(e.count).append(':').append(e.last);
  }
  return sb.toString();
 }
 /** Learn/bump one email, cap the store at max keeping best ranked. */
 public static List<EmailEntry> learnEmail(List<EmailEntry> entries,
   String email,long now,int max){
  List<EmailEntry> out=new ArrayList<>();
  if(entries!=null)out.addAll(entries);
  String e=email==null?"":email.trim().toLowerCase(Locale.US);
  if(!isEmail(e))return out;
  for(int i=0;i<out.size();i++)if(out.get(i).email.equals(e)){
   out.set(i,new EmailEntry(e,Math.min(999,out.get(i).count+1),now));
   return capEmails(out,now,max);
  }
  out.add(new EmailEntry(e,1,now));
  return capEmails(out,now,max);
 }
 private static List<EmailEntry> capEmails(List<EmailEntry> in,long now,int max){
  if(in.size()<=max)return in;
  List<EmailEntry> sorted=new ArrayList<>(in);
  Collections.sort(sorted,(a,b)->Double.compare(
    emailScore(b,now),emailScore(a,now)));
  return new ArrayList<>(sorted.subList(0,Math.max(0,max)));
 }
 public static double emailScore(EmailEntry e,long now){
  double ageDays=e.last<=0?0:Math.max(0,(now-e.last)/86400000.0);
  return Math.log1p(e.count)*2.0+Math.pow(0.5,ageDays/30.0);
 }
 /** Rank saved emails for a typed fragment: full/local prefix first,
  *  then domain completion after @, frequency+recency breaks ties.
  *  An exact already-complete email is not re-suggested. */
 public static List<String> rankEmails(String fragment,
   List<EmailEntry> entries,long now,int max){
  List<String> out=new ArrayList<>();
  if(fragment==null||entries==null)return out;
  String frag=fragment.trim().toLowerCase(Locale.US);
  // Empty fragment = login field with nothing typed yet: offer the
  // most-used saved addresses. One stray letter is too little.
  if(frag.length()==1)return out;
  List<Object[]> scored=new ArrayList<>();
  for(EmailEntry e:entries){
   if(e.email.equals(frag))continue;
   String local=e.email.substring(0,e.email.indexOf('@'));
   double tier;
   if(frag.isEmpty())tier=0.5;
   else if(e.email.startsWith(frag))tier=0;
   else if(local.startsWith(frag))tier=0.2;
   else if(frag.contains("@")
     &&e.email.startsWith(frag.substring(0,frag.indexOf('@')+1))
     &&e.email.substring(e.email.indexOf('@')+1)
        .startsWith(frag.substring(frag.indexOf('@')+1)))tier=0.4;
   else if(local.contains(frag)||e.email.contains(frag))tier=1.0;
   else continue;
   scored.add(new Object[]{e.email,tier-emailScore(e,now)*0.1});
  }
  Collections.sort(scored,(a,b)->Double.compare((Double)a[1],(Double)b[1]));
  for(Object[] s:scored){
   if(!out.contains((String)s[0]))out.add((String)s[0]);
   if(out.size()>=max)break;
  }
  return out;
 }

}
