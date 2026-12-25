package cn.local.pinpoint;
class Check{
 public static void main(String[]a){
 for(int max:new int[]{90,180}){
 for(double v:new double[]{-max,max,0,-1.05,26.58243})if(Point.parse(" "+v,max)!=v)throw new AssertionError();
 for(String v:new String[]{"","NaN","Infinity","1,23","--2","1e3",max+".01","-"+max+".01"})try{Point.parse(v,max);throw new AssertionError();}catch(IllegalArgumentException ok){}
 }
 System.out.println("26 passed");
 }
}
