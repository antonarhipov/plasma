---
# plasma-j3hg
title: Landing page on GitHub Pages
status: completed
type: feature
priority: normal
created_at: 2026-12-30T19:10:13Z
updated_at: 2026-12-30T19:17:01Z
---

Static landing page (design B from the canvas) in docs/, Jekyll layout for the guide and API pages, GitHub Pages from main:/docs.

## Checklist

- [x] Landing page (design B): docs/index.html, assets/site.css, assets/hero.js
- [x] Jekyll layout so guide.md, api.md and parity.md render in the same look
- [x] Checked at desktop and phone widths; animation verified in a real browser clock
- [x] Enable GitHub Pages (main:/docs) and verify the live site

## Summary of Changes

The site is live at https://antonarhipov.com/plasma/ (GitHub Pages from `main:/docs`; the
account's custom domain applies). `docs/index.html` is the landing page (design B), with
`assets/site.css` and `assets/hero.js`; `_layouts/default.html` renders guide, API and parity
pages from the Markdown. Verified live: all pages 200, code blocks readable, animation runs to
the end in a real browser. README and the repository homepage point at the site.
