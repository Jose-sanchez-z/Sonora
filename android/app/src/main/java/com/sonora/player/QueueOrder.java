package com.sonora.player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Apply playlist edits to existing media items, retaining their player timeline identities. */
final class QueueOrder {
  interface Editor {
    void remove(int index);

    void move(int from, int until, int to);

    void insert(int index, String id);
  }

  static void apply(List<String> existing, List<String> desired, Editor editor) {
    List<String> order = new ArrayList<>(existing);
    Map<String, Integer> wanted = new HashMap<>();
    for (String id : desired) wanted.put(id, wanted.getOrDefault(id, 0) + 1);
    for (int i = order.size() - 1; i >= 0; i--) {
      String id = order.get(i);
      int count = wanted.getOrDefault(id, 0);
      if (count > 0) {
        wanted.put(id, count - 1);
      } else {
        editor.remove(i);
        order.remove(i);
      }
    }
    for (int i = 0; i < desired.size(); i++) {
      String id = desired.get(i);
      if (i < order.size() && id.equals(order.get(i))) continue;
      int from = i;
      while (from < order.size() && !id.equals(order.get(from))) from++;
      if (from == order.size()) {
        editor.insert(i, id);
        order.add(i, id);
        continue;
      }
      int count = 1;
      while (from + count < order.size()
          && i + count < desired.size()
          && order.get(from + count).equals(desired.get(i + count))) count++;
      editor.move(from, from + count, i);
      List<String> block = new ArrayList<>(order.subList(from, from + count));
      order.subList(from, from + count).clear();
      order.addAll(i, block);
      i += count - 1;
    }
  }
}
