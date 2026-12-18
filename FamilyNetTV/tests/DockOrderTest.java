package ru.familynet.tv;

public final class DockOrderTest {
    private static void equal(String result,String expected){if(!result.equals(expected))throw new AssertionError(result+" != "+expected);}
    public static void main(String[] args) {
        equal(DockOrder.normalized(null),"0123");
        equal(DockOrder.normalized("0013"),"0123");
        equal(DockOrder.normalized("1302"),"1302");
        equal(DockOrder.moveTo("0123",0,3),"1230");
        equal(DockOrder.moveTo("1230",0,0),"0123");
        equal(DockOrder.moveBy("0123",1,1),"0213");
        equal(DockOrder.moveBy("0213",1,-1),"0123");
        equal(DockOrder.moveBy("0123",0,-1),"0123");
        equal(DockOrder.moveBy("0123",3,1),"0123");
        equal(DockOrder.moveTo("0123",9,2),"0123");
        System.out.println("DockOrderTest passed");
    }
}
