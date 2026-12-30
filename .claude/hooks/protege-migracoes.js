// PreToolUse (Edit|Write): bloqueia alterações em migrações Flyway já presentes no master.
// Migrações que só existem no branch atual, commitadas ou não, podem ser editadas livremente.
const { execFileSync } = require("node:child_process");
const path = require("node:path");

const input = JSON.parse(require("node:fs").readFileSync(0, "utf8"));
const file = path.resolve(input.cwd || ".", input.tool_input?.file_path || "");

const isMigration = /\/src\/main\/resources\/db\/migration\/(.+\/)?V[^/]*__[^/]*\.sql$/i;
if (!isMigration.test(file.replace(/\\/g, "/"))) process.exit(0);

// O branch principal é o master. O remoto e o local são consultados, pois um
// pode estar atrás do outro. Não há fetch: vale o último estado baixado.
const MAIN_REFS = ["origin/master", "master"];

// Compara só o nome do arquivo entre todas as pastas de migração da ref, para
// continuar valendo se o projeto mudar de lugar no repositório.
function filesInRef(ref) {
  try {
    return execFileSync("git", ["ls-tree", "-r", "--full-tree", "--name-only", "-z", ref], {
      cwd: repoDir,
      encoding: "utf8",
      stdio: ["ignore", "pipe", "ignore"],
    })
      .split("\0")
      .filter((entry) => entry.includes("src/main/resources/db/migration/"))
      .map((entry) => path.posix.basename(entry));
  } catch {
    return []; // ref inexistente
  }
}

// A pasta do arquivo pode ainda não existir; sobe até uma que exista.
let repoDir = path.dirname(file);
while (!require("node:fs").existsSync(repoDir)) repoDir = path.dirname(repoDir);

const name = path.basename(file).toLowerCase();
if (MAIN_REFS.some((ref) => filesInRef(ref).some((e) => e.toLowerCase() === name))) {
  console.error(
    `Bloqueado: ${path.basename(file)} já está no master. ` +
      "Não edite migrações aplicadas; crie uma nova V<n>__NOME.sql."
  );
  process.exit(2);
}
