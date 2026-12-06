const fs = require('fs');
const path = require('path');
const { spawnSync } = require('child_process');

const ROOT = path.resolve(__dirname, '..');
const TARGET_DIRS = ['src', 'tests', 'scripts'];

function collectJsFiles(dir) {
  const results = [];
  if (!fs.existsSync(dir)) return results;

  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      results.push(...collectJsFiles(fullPath));
    } else if (entry.isFile() && entry.name.endsWith('.js')) {
      results.push(fullPath);
    }
  }
  return results;
}

function stripCommentsAndStrings(source) {
  return source
    .replace(/\/\*[\s\S]*?\*\//g, '')
    .replace(/(^|[^:\\])\/\/.*$/gm, '$1')
    .replace(/(['"`])(?:\\.|(?!\1).)*\1/g, '""');
}

function stripCommentsOnly(source) {
  return source
    .replace(/\/\*[\s\S]*?\*\//g, '')
    .replace(/(^|[^:\\])\/\/.*$/gm, '$1');
}

function findLintIssues(filePath) {
  const issues = [];
  const raw = fs.readFileSync(filePath, 'utf8');
  const withoutComments = stripCommentsOnly(raw);
  const code = stripCommentsAndStrings(raw);
  const rel = path.relative(ROOT, filePath);

  if (/\bdebugger\b/.test(code)) {
    issues.push(`${rel}: disallowed 'debugger' statement`);
  }
  if (/\bvar\s+[A-Za-z_$]/.test(code)) {
    issues.push(`${rel}: use 'const' or 'let' instead of 'var'`);
  }
  if (/\beval\s*\(/.test(code) || /\bnew\s+Function\s*\(/.test(code)) {
    issues.push(`${rel}: disallowed dynamic code execution (eval / new Function)`);
  }

  // Verify every relative CommonJS require target resolves on disk.
  const reqRegex = /\brequire\(\s*['"](\.[^'"]+)['"]\s*\)/g;
  let match;
  while ((match = reqRegex.exec(withoutComments)) !== null) {
    const spec = match[1];
    const resolvedBase = path.resolve(path.dirname(filePath), spec);
    const exists =
      fs.existsSync(resolvedBase) ||
      fs.existsSync(`${resolvedBase}.js`) ||
      fs.existsSync(`${resolvedBase}.json`) ||
      fs.existsSync(path.join(resolvedBase, 'index.js'));
    if (!exists) {
      issues.push(`${rel}: unresolved relative require '${spec}'`);
    }
  }

  return issues;
}

const files = TARGET_DIRS.flatMap((dir) => collectJsFiles(path.join(ROOT, dir)));
let failures = 0;

for (const file of files) {
  const res = spawnSync(process.execPath, ['--check', file], { encoding: 'utf8' });
  if (res.status !== 0) {
    failures += 1;
    console.error(`Syntax check failed: ${path.relative(ROOT, file)}`);
    if (res.stderr) console.error(res.stderr.trim());
  }

  const staticIssues = findLintIssues(file);
  if (staticIssues.length > 0) {
    failures += staticIssues.length;
    staticIssues.forEach((msg) => console.error(`Static lint failed: ${msg}`));
  }
}

if (failures > 0) {
  console.error(`Checked ${files.length} JS files; ${failures} issue(s) found.`);
  process.exit(1);
}

console.log(`Static & syntax checks passed across ${files.length} JS files.`);
