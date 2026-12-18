package ru.familynet.tv;

/** The layout order is stored separately from app and icon choices for each slot. */
final class DockOrder {
    static final String DEFAULT="0123";
    private DockOrder() {}
    static String normalized(String saved) {
        if(saved==null||saved.length()!=4)return DEFAULT;
        int seen=0;
        for(int i=0;i<4;i++){
            int n=saved.charAt(i)-'0';
            if(n<0||n>3||(seen&(1<<n))!=0)return DEFAULT;
            seen|=1<<n;
        }
        return saved;
    }
    static int indexOf(String order,int slot) {return normalized(order).indexOf((char)('0'+slot));}
    static String moveTo(String existing,int slot,int position) {
        String order=normalized(existing);
        int from=indexOf(order,slot);
        if(from<0||position<0||position>=4||position==from)return order;
        StringBuilder next=new StringBuilder(order);
        next.deleteCharAt(from);
        next.insert(position,(char)('0'+slot));
        return next.toString();
    }
    static String moveBy(String order,int slot,int offset) {
        int position=indexOf(order,slot);
        if(position<0)return normalized(order);
        return moveTo(order,slot,Math.max(0,Math.min(3,position+offset)));
    }
}
