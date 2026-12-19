package ru.familynet.tv;
public final class DockOrderTest {
    private static void equal(Object result,Object expected){if(!result.equals(expected))throw new AssertionError(result+" != "+expected);}
    public static void main(String[] args) {
        equal(DockOrder.count(0),1);equal(DockOrder.count(8),8);equal(DockOrder.count(9),8);
        equal(DockOrder.normalized(null),"01234567");
        equal(DockOrder.normalized("0013"),"01234567");
        equal(DockOrder.normalized("01234566"),"01234567");
        equal(DockOrder.normalized("1302"),"13024567");
        equal(DockOrder.moveTo("0123",0,3),"12304567");
        equal(DockOrder.moveTo("1230",0,0),"01234567");
        equal(DockOrder.moveBy("0123",1,1),"02134567");
        equal(DockOrder.moveBy("0213",1,-1),"01234567");
        equal(DockOrder.moveBy("0123",0,-1),"01234567");
        equal(DockOrder.moveBy("01234567",7,1),"01234567");
        equal(DockOrder.moveTo("0123",9,2),"01234567");
        equal(DockOrder.moveTo("13024567",7,0),"71302456");
        equal(DockOrder.moveTo("71302456",7,7),"13024567");
        equal(DockOrder.indexOf("71302456",7),0);
        System.out.println("DockOrderTest passed");
    }
}
