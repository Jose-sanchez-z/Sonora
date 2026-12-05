package com.sonora.player;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Reads one bounded group of records from the disk-backed scan snapshot. */
final class ScanPage {
  final List<String> records = new ArrayList<>();
  boolean finished;

  static ScanPage read(BufferedReader reader) throws IOException {
    ScanPage page = new ScanPage();
    int chars = 0;
    while (page.records.size() < 64 && chars < 64 * 1024) {
      String record = reader.readLine();
      if (record == null) {
        page.finished = true;
        break;
      }
      page.records.add(record);
      chars += record.length();
    }
    return page;
  }
}
