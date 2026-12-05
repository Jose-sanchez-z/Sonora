package com.sonora.player;

import static org.junit.Assert.*;

import java.util.*;
import org.junit.Test;

public class QueueOrderTest {
  @Test
  public void reordersAndDeletesWithoutReplacingThePlayingItem() {
    List<String> timeline = new ArrayList<>(Arrays.asList("a", "b", "playing", "c", "d"));
    QueueOrder.Editor editor =
        new QueueOrder.Editor() {
          public void remove(int index) {
            assertNotEquals("playing", timeline.remove(index));
          }

          public void move(int from, int until, int to) {
            List<String> block = new ArrayList<>(timeline.subList(from, until));
            timeline.subList(from, until).clear();
            timeline.addAll(to, block);
          }

          public void insert(int index, String id) {
            fail("Reordering must reuse existing media items");
          }
        };
    for (List<String> next :
        Arrays.asList(
            Arrays.asList("d", "a", "b", "playing", "c"),
            Arrays.asList("d", "playing", "c"),
            Arrays.asList("playing", "c", "d"),
            Collections.singletonList("playing"))) {
      QueueOrder.apply(timeline, next, editor);
      assertEquals(next, timeline);
    }
  }
}
