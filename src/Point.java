package cn.local.pinpoint;
final class Point {
 static double parse(String raw,int max){
  String s=raw.trim().replace('−','-').replace('。','.');
  if(!s.matches("[+-]?(?:[0-9]+(?:[.][0-9]*)?|[.][0-9]+)")) throw new IllegalArgumentException();
  double d=Double.parseDouble(s);
  if(Math.abs(d)>max)throw new IllegalArgumentException();
  return d;
 }
}
