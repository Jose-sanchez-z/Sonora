export function backDestination({ sheet, panel, full, searching, collection }) {
  if (sheet) return "sheet";
  if (panel) return "panel";
  if (full) return "player";
  if (searching) return "search";
  if (collection) return "collection";
  return "home";
}
