package com.sleekkeyboard.app;
import java.util.*;
/** Pure typing-core logic: touch decisions, spatial scoring, diagnostics. */
public final class TypingTools {
 private TypingTools(){}
 public static final class Diag {
  private static final ArrayDeque<String> EVENTS=new ArrayDeque<>();
  private static int spaceDown,spaceCommit,spaceDropped,cancelled;
  public static synchronized void log(String s){
   EVENTS.addLast(System.currentTimeMillis()+" "+s);
   while(EVENTS.size()>160)EVENTS.removeFirst();
  }
  public static synchronized void spaceDown(){spaceDown++;log("space down #"+spaceDown);}
  public static synchronized void spaceCommit(String why){spaceCommit++;log("space commit #"+spaceCommit+" "+why);}
  public static synchronized void spaceDropped(String why){spaceDropped++;log("SPACE DROPPED "+why);}
  public static synchronized void cancelled(String key){cancelled++;log("pointer cancelled key="+key);}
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
  int[] pa=pos(a),pb=pos(b);
  if(pa==null||pb==null)return 3;
  double dx=pa[1]-pb[1]+(pa[0]-pb[0])*0.35,dy=pa[0]-pb[0];
  return Math.hypot(dx,dy);
 }
 static int[] pos(char c){
  c=Character.toLowerCase(c);
  for(int r=0;r<ROWS.length;r++){int i=ROWS[r].indexOf(c);if(i>=0)return new int[]{r,i};}
  return null;
 }
 public static boolean adjacent(char a,char b){return keyDistance(a,b)<=1.45;}
 public static double weightedDist(String a,String b){
  int la=a.length(),lb=b.length();double[][] d=new double[la+1][lb+1];
  for(int i=0;i<=la;i++)d[i][0]=i;
  for(int j=0;j<=lb;j++)d[0][j]=j;
  for(int i=1;i<=la;i++)for(int j=1;j<=lb;j++){
   char ca=a.charAt(i-1),cb=b.charAt(j-1);
   double sub=ca==cb?0:Math.min(1.0,0.28+keyDistance(ca,cb)*0.28);
   d[i][j]=Math.min(Math.min(d[i-1][j]+1,d[i][j-1]+1),d[i-1][j-1]+sub);
   if(i>1&&j>1&&ca==b.charAt(j-2)&&a.charAt(i-2)==cb)
    d[i][j]=Math.min(d[i][j],d[i-2][j-2]+0.55);
  }
  return d[la][lb];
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
 public static List<String> dedupe(List<String> in,int max){
  List<String> out=new ArrayList<>();Set<String> seen=new HashSet<>();
  if(in!=null)for(String s:in){
   if(s==null)continue;String k=s.toLowerCase(Locale.US);
   if(seen.add(k))out.add(s);
   if(out.size()>=max)break;
  }
  return out;
 }
}
