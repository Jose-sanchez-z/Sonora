package com.sonora.player;

import static org.junit.Assert.*;

import java.io.*;
import org.junit.Test;

public class ScanPageTest {
  @Test
  public void scansAnIndexLargerThanTheHeapInOrder() throws Exception {
    File index = File.createTempFile("sonora-page-test", ".txt");
    try {
      String padding = "x".repeat(8192);
      try (BufferedWriter out = new BufferedWriter(new FileWriter(index))) {
        for (int i = 0; i < 20000; i++) {
          out.write(i + ":" + padding);
          out.newLine();
        }
      }
      int seen = 0;
      try (BufferedReader reader = new BufferedReader(new FileReader(index))) {
        ScanPage page;
        do {
          page = ScanPage.read(reader);
          assertTrue(page.records.size() <= 8);
          for (String row : page.records) assertTrue(row.startsWith((seen++) + ":"));
        } while (!page.finished);
      }
      assertEquals(20000, seen);
    } finally {
      index.delete();
    }
  }

  @Test
  public void emptyIndexFinishesImmediately() throws Exception {
    ScanPage page = ScanPage.read(new BufferedReader(new StringReader("")));
    assertTrue(page.records.isEmpty());
    assertTrue(page.finished);
  }
}
