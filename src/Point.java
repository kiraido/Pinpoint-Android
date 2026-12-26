package cn.local.pinpoint;
final class Point {
 static double parse(String raw,int max){
  if(raw==null||raw.length()>128)throw new IllegalArgumentException();
  String s=raw.trim().replace('−','-').replace('。','.');
  if(!s.matches("[+-]?(?:[0-9]+(?:[.][0-9]*)?|[.][0-9]+)")) throw new IllegalArgumentException();
  java.math.BigDecimal value=new java.math.BigDecimal(s);
  if(value.abs().compareTo(java.math.BigDecimal.valueOf(max))>0)throw new IllegalArgumentException();
  return value.doubleValue();
 }
 static String pair(String x,String y){
  parse(x,180);parse(y,90);
  return (x.trim()+","+y.trim()).replace('−','-').replace('。','.');
 }
}
