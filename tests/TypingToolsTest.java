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
  TypingTools.Diag.clear();TypingTools.Diag.spaceDown();TypingTools.Diag.spaceCommit("test");
  ok(TypingTools.Diag.report().contains("commits=1"),"diag report");
  System.out.println("TypingToolsTest "+(n-f)+"/"+n);
  if(f>0)System.exit(1);
 }
}
