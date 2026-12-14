package com.sjtu.wananxiaoji;
public class NightIntervalsCheck {
 static void eq(long got,long want){if(got!=want)throw new AssertionError(got+" != "+want);}
 public static void main(String[] args){
  NightIntervals t=new NightIntervals(1000);
  eq(t.duration(10000000),-1);
  t.event(61000,16);t.event(62000,17);t.event(63000,15);t.event(70000,16);
  t.event(81000,15);t.event(90000,18);
  eq(t.duration(330000),300000);eq(NightIntervals.verdict(t.duration(330000)),1);
  eq(NightIntervals.verdict(t.duration(330001)),0);
  t.event(340000,16);t.event(340010,16);eq(t.duration(800000),310000);
  t.event(850000,26);eq(t.duration(900000),-1);eq(NightIntervals.verdict(-1),-1);
  t=new NightIntervals(0);t.event(5,16);t.event(3,15);eq(t.duration(800),-1);
  System.out.println("NightIntervalsCheck passed");
 }
}
