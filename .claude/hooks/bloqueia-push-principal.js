// PreToolUse (Bash|PowerShell): bloqueia `git push` cujo destino é master ou main.
const { execFileSync } = require("node:child_process");
const path = require("node:path");

const input = JSON.parse(require("node:fs").readFileSync(0, "utf8"));
const command = input.tool_input?.command || "";
const isProtected = (ref) => /^(refs\/heads\/|heads\/)?(master|main)$/.test(ref);

// Divide o comando em comandos simples, sem quebrar textos entre aspas.
const segments = [[]];
const lexer = /"((?:\\.|[^"\\])*)"|'([^']*)'|(&&|\|\||[;|&\n(){}])|([^\s"';|&(){}]+)/g;
for (const [, double, single, separator, word] of command.matchAll(lexer)) {
  if (separator) segments.push([]);
  else segments.at(-1).push(double ?? single ?? word);
}

function git(cwd, ...args) {
  try {
    return execFileSync("git", args, { cwd, encoding: "utf8", stdio: ["ignore", "pipe", "ignore"] }).trim();
  } catch {
    return "";
  }
}

function block(reason) {
  console.error(`Bloqueado: ${reason} Não faça push direto na principal; use um branch e abra um pull request.`);
  process.exit(2);
}

let cwd = input.cwd || ".";
let switchedTo; // branch trocado por um comando anterior na mesma linha

for (const words of segments) {
  if (words[0] === "cd" && words[1]) cwd = path.resolve(cwd, words[1]);

  let i = words.findIndex((w) => /(^|[\\/])git(\.exe)?$/i.test(w));
  if (i < 0) continue;

  let dir = cwd;
  for (i++; words[i]?.startsWith("-"); i++) {
    if (words[i] === "-C") dir = path.resolve(dir, words[++i] || ".");
    else if (words[i] === "-c") i++;
  }

  const [subcommand, ...args] = words.slice(i);
  if (subcommand === "switch" || subcommand === "checkout") {
    if (!args.includes("--")) switchedTo = args.filter((a) => !a.startsWith("-"))[0] ?? switchedTo;
  }
  if (subcommand !== "push") continue;

  const positional = [];
  for (let j = 0; j < args.length; j++) {
    if (/^(--all|--mirror|--branches)$/.test(args[j])) block(`${args[j]} inclui a branch principal.`);
    if (/^(-o|--push-option|--receive-pack|--exec)$/.test(args[j])) j++;
    else if (!args[j].startsWith("-") && !/^\d*[<>]/.test(args[j])) positional.push(args[j]);
  }

  const current = switchedTo || git(dir, "symbolic-ref", "--short", "-q", "HEAD");
  const refspecs = positional.slice(1); // o primeiro é o remoto

  if (refspecs.length === 0) {
    const upstream = switchedTo ? "" : git(dir, "rev-parse", "--abbrev-ref", "@{push}");
    if (isProtected(current) || /\/(master|main)$/.test(upstream)) {
      block("este push iria para a branch principal.");
    }
  }

  for (const refspec of refspecs) {
    const spec = refspec.replace(/^\+/, "");
    if (spec === ":") block("o refspec ':' pode incluir a branch principal.");
    let target = spec.includes(":") ? spec.slice(spec.indexOf(":") + 1) : spec;
    if (target === "HEAD" || target === "@") target = current;
    if (isProtected(target)) block(`o destino é ${target}.`);
  }
}
