package gsg.client.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/** 실제 카드 UI로 같은 월 묶음의 생성·유지·해제·획득·크기 변경을 검사한다. */
public final class FloorStackCheck {
    private static int checks;
    private static void check(boolean valid, String message) {
        checks++;
        if (!valid) throw new AssertionError(message);
    }
    private static Object field(Object object, String name) throws Exception {
        Field f = object.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(object);
    }
    @SuppressWarnings("unchecked")
    private static Rectangle bounds(FloorPane pane, int id) throws Exception {
        List<Integer> ids = (List<Integer>) field(pane, "ids");
        List<CardView> cards = (List<CardView>) field(pane, "cardViews");
        return cards.get(ids.indexOf(id)).getBounds();
    }
    private static void stack(FloorPane pane, int a, int b, int c) throws Exception {
        Rectangle first = bounds(pane,a), second = bounds(pane,b), third = bounds(pane,c);
        check(first.intersects(second) && first.intersects(third), "same month overlaps");
        check(!first.equals(second) && !second.equals(third), "three card edges remain visible");
        Rectangle area = first.union(second).union(third);
        check(area.width < first.width * 3, "compact stack footprint");
        check(!area.intersects((Rectangle)field(pane,"deckRect")), "stack avoids stock");
    }
    @SuppressWarnings("unchecked")
    private static void inside(FloorPane pane) throws Exception {
        for (CardView card : (List<CardView>)field(pane,"cardViews")) {
            Rectangle r=card.getBounds();
            check(r.x>=0 && r.y>=0 && r.getMaxX()<=pane.getWidth() && r.getMaxY()<=pane.getHeight(),"card inside floor");
        }
    }
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                for (int iteration=0;iteration<30;iteration++) {
                    FloorPane pane = new FloorPane(); pane.setSize(1200,420); pane.setStock(22);
                    pane.setCards(List.of(1,2,5,6,7,9,13)); pane.doLayout();
                    check(!bounds(pane,1).intersects(bounds(pane,2)),"two same-month cards remain separate");
                    pane.setCards(List.of(1,2,3,5,6,7,9,13)); pane.doLayout();
                    stack(pane,1,2,3); stack(pane,5,6,7); inside(pane);
                    check(((Map<?,?>)field(pane,"stackCounts")).size()==2,"two independent month groups");
                    List<Rectangle> before=new ArrayList<>();
                    for(int id:List.of(1,2,3,5,6,7,9,13)) before.add(bounds(pane,id));
                    pane.doLayout();
                    int index=0;
                    for(int id:List.of(1,2,3,5,6,7,9,13)) check(before.get(index++).equals(bounds(pane,id)),"unchanged layout stable");
                    if(iteration==0) {
                        BufferedImage image=new BufferedImage(1200,420,BufferedImage.TYPE_INT_RGB);
                        Graphics2D g=image.createGraphics();g.setColor(new Color(35,105,66));g.fillRect(0,0,1200,420);pane.paint(g);g.dispose();
                        Files.createDirectories(Path.of("integration-results"));
                        ImageIO.write(image,"png",Path.of("integration-results/floor-stacks-20261217.png").toFile());
                    }
                    pane.setSize(950,220);pane.doLayout();stack(pane,1,2,3);stack(pane,5,6,7);inside(pane);
                    pane.setStock(0);pane.doLayout();stack(pane,1,2,3);
                    pane.setCards(List.of(1,2,5,6,7,9,13));pane.doLayout();
                    check(!bounds(pane,1).intersects(bounds(pane,2)),"stack dissolves when fewer than three remain");
                    pane.setCards(List.of(9,13));pane.doLayout();
                    check(((Map<?,?>)field(pane,"stackCounts")).isEmpty(),"captured stack is removed");
                    check(((List<?>)field(pane,"cardViews")).size()==2,"all captured cards disappear");
                }
            } catch(Exception error) {throw new RuntimeException(error);}
        });
        System.out.println("FLOOR STACK PASS: two-to-three transition, two month groups, visible overlap, count labels, stable layout, resize, empty stock, dissolve and capture removal; "+checks+" checks");
    }
}
