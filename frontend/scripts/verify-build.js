const fs = require('fs');
const path = require('path');

const BUILD_DIR = path.resolve(__dirname, '..', 'build');

const REQUIRED_FILES = [
  'index.html',
  'favicon.ico',
  'favicon.svg',
  'favicon-16x16.png',
  'favicon-32x32.png',
  'apple-touch-icon.png',
  'logo192.png',
  'logo512.png',
  'og-image.png',
  'manifest.json',
  'robots.txt',
  'sitemap.xml',
  'placeholder-product.svg',
  'placeholder-collection.svg',
];

function main() {
  if (!fs.existsSync(BUILD_DIR)) {
    console.error(`Build directory missing: ${BUILD_DIR}`);
    process.exit(1);
  }

  const missing = REQUIRED_FILES.filter(
    (rel) => !fs.existsSync(path.join(BUILD_DIR, rel))
  );
  if (missing.length > 0) {
    console.error(`Missing required production assets: ${missing.join(', ')}`);
    process.exit(1);
  }

  const indexHtml = fs.readFileSync(path.join(BUILD_DIR, 'index.html'), 'utf8');
  const requiredSnippets = [
    '<meta name="description"',
    'property="og:image" content="https://',
    'application/ld+json',
    'rel="icon"',
    'rel="manifest"',
  ];
  const missingSnippets = requiredSnippets.filter((snippet) => !indexHtml.includes(snippet));
  if (missingSnippets.length > 0) {
    console.error(`index.html missing required SEO tags: ${missingSnippets.join(', ')}`);
    process.exit(1);
  }

  const manifest = JSON.parse(fs.readFileSync(path.join(BUILD_DIR, 'manifest.json'), 'utf8'));
  if (!manifest.short_name || !manifest.name || !Array.isArray(manifest.icons) || manifest.icons.length === 0) {
    console.error('manifest.json missing required fields');
    process.exit(1);
  }

  console.log(`Production build verified (${REQUIRED_FILES.length} required assets + SEO tags present).`);
}

main();
