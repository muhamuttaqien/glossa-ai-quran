-- Run against the Quran.com image generator's MySQL volume after rendering
-- all 604 pages at width 1300. Columns are tab-separated in mysql -B output.
SELECT
  gpl.page_number,
  gpl.line_number,
  ga.sura_number,
  ga.ayah_number,
  gpl.position,
  b.min_x,
  b.max_x,
  b.min_y,
  b.max_y,
  gt.name
FROM glyph_page_line_bbox AS b
JOIN glyph_page_line AS gpl ON gpl.glyph_page_line_id = b.glyph_page_line_id
JOIN glyph_ayah AS ga ON ga.glyph_id = gpl.glyph_id
JOIN glyph AS g ON g.glyph_id = gpl.glyph_id
LEFT JOIN glyph_type AS gt ON gt.glyph_type_id = g.glyph_type_id
WHERE b.img_width = 1300
ORDER BY gpl.page_number, gpl.line_number, gpl.position DESC;
