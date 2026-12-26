package cn.local.pinpoint;
final class Point {
 static double parse(String raw,int max){
  if(raw==null)throw new IllegalArgumentException();
  String s=raw.trim().replace('−','-').replace('。','.');
  if(!s.matches("[+-]?(?:[0-9]+(?:[.][0-9]*)?|[.][0-9]+)")) throw new IllegalArgumentException();
  double d=Double.parseDouble(s);
  if(Math.abs(d)>max)throw new IllegalArgumentException();
  return d;
 }
 static String pair(String x,String y){
  parse(x,180);parse(y,90);
  return (x.trim()+","+y.trim()).replace('−','-').replace('。','.');
 }
}
