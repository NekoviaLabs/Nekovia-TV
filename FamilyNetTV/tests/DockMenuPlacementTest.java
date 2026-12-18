package ru.familynet.tv;

public final class DockMenuPlacementTest {
    private static void must(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String[] args) {
        DockMenuPlacement tv=DockMenuPlacement.near(1280,720,75,570,170,100,300,230,8);
        must(tv.top+tv.height==562&&tv.left==10&&tv.height==230&&tv.width==300);
        DockMenuPlacement right=DockMenuPlacement.near(1280,720,1100,570,145,100,300,230,8);
        must(right.left+right.width==1272&&right.top+right.height<=570);
        DockMenuPlacement upper=DockMenuPlacement.near(1280,720,500,40,120,100,300,230,8);
        must(upper.top==148&&upper.height==230);
        DockMenuPlacement handset=DockMenuPlacement.near(300,200,234,130,45,46,360,240,8);
        must(handset.width<=284&&handset.left>=8&&handset.top>=8&&handset.top+handset.height<=130);
        System.out.println("DockMenuPlacementTest passed");
    }
}
