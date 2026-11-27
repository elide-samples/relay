import { Buffer } from "node:buffer";
import { copyFileSync, existsSync, mkdirSync, readFileSync, rmSync } from "node:fs";
import { join } from "node:path";

const MYNA_JAR = ".dev/myna/myna.jar";
const MYNA_CLASSES = ".dev/myna/classes";
const SEAM_OUT = ".dev/generated/seam";
const JAVA_OUT = ".dev/generated/java";
const NATIVE_OUT = ".dev/native";

export default ({ task, config, layout }: ElideBuild) => {
  const crate = String(config.crate);
  const seam = String(config.seam);
  const library = String(config.library);

  const cargoArgs = ["--locked", "--manifest-path", `${crate}/Cargo.toml`, "--target-dir", ".dev/cargo"];
  const cargoEnv = { env: { SEAM_GENERATED: join(layout.projectDir, SEAM_OUT) } };

  task(
    "myna-jar",
    {
      description: `Compile the Myna ${config.myna} binding generator`,
      default: false,
      outputs: [MYNA_JAR],
      prepare: (ctx) => {
        ctx.inputs.value("myna", ctx.config.myna);
        ctx.inputs.value("mynaIntegrity", ctx.config.mynaIntegrity);
      },
    },
    (ctx) => {
      // Elide links a downloaded tool at <name>/<version>/<digest>, the digest being the first
      // 12 hex characters of the archive's SHA-256, which is what the integrity pin holds.
      const sha256 = String(ctx.config.mynaIntegrity).replace(/^sha256-/, "");
      const digest = Buffer.from(sha256, "base64").toString("hex").slice(0, 12);
      const home = join(ctx.layout.dependencies, "toolchains", "myna", String(ctx.config.myna), digest);
      const compiled = ctx.tools.javac({
        sources: [join(home, "src/main/java")],
        out: MYNA_CLASSES,
        args: ["--release", "25"],
      });
      if (!compiled.ok) return ctx.fail("Myna's generator did not compile");

      const packed = ctx.tools.jar({
        out: MYNA_JAR,
        entries: [{ from: MYNA_CLASSES }],
        mainClass: "dev.elide.myna.cli.Main",
        quiet: true,
      });
      if (!packed.ok) ctx.fail("Myna's generator could not be packaged");
    },
  );

  task(
    "myna-generate",
    {
      description: "Generate the Rust and Java FFM bindings from the seam",
      dependsOn: "myna-jar",
      before: "compile",
      inputs: [seam],
      outputs: [SEAM_OUT, JAVA_OUT],
      prepare: (ctx) => {
        ctx.inputs.value("myna", ctx.config.myna);
      },
    },
    (ctx) => {
      const root = ctx.layout.projectDir;
      const text = readFileSync(join(root, seam), "utf8");
      const javaPackage = /\bjava_package=(\S+)/.exec(text)?.[1];
      const javaClass = /\bjava_class=(\S+)/.exec(text)?.[1];
      if (!javaPackage || !javaClass) return ctx.fail(`${seam} needs java_package and java_class on its module line`);

      rmSync(join(root, SEAM_OUT), { recursive: true, force: true });
      rmSync(join(root, JAVA_OUT), { recursive: true, force: true });
      const generated = ctx.exec("java", ["-jar", MYNA_JAR, "generate", seam, "--out", SEAM_OUT]);
      if (!generated.ok) return ctx.fail(`myna generate exited ${generated.exitCode}`);

      // Only the FFM bindings are copied. The Native Image ones need the Graal SDK to compile.
      const targetDir = join(root, JAVA_OUT, ...javaPackage.split("."));
      mkdirSync(targetDir, { recursive: true });
      for (const file of [`${javaClass}FFM.java`, `${javaClass}Constants.java`]) {
        copyFileSync(join(root, SEAM_OUT, file), join(targetDir, file));
      }
    },
  );

  task(
    "cargo-build",
    {
      description: `Build lib${library} with cargo`,
      dependsOn: "myna-generate",
      before: ["compile", "jvm-main-resources"],
      inputs: [`${crate}/Cargo.toml`, `${crate}/Cargo.lock`, `${crate}/src/**/*.rs`, `${crate}/src/**/*.sql`, `${SEAM_OUT}/seam.rs`],
      outputs: [NATIVE_OUT],
      // The library is built for this host, so it must not be shared with other build machines through the cache.
      cache: false,
      prepare: (ctx) => {
        ctx.inputs.value("rust", ctx.config.rust);
      },
    },
    (ctx) => {
      const built = ctx.exec("cargo", ["build", ...cargoArgs, "--release"], cargoEnv);
      if (!built.ok) return ctx.fail(`cargo build exited ${built.exitCode}`);

      const release = join(ctx.layout.buildDir, "cargo", "release");
      const names = [`lib${library}.dylib`, `lib${library}.so`, `${library}.dll`];
      const name = names.find((candidate) => existsSync(join(release, candidate)));
      if (!name) return ctx.fail(`cargo produced none of ${names.join(", ")} in ${release}`);

      const out = join(ctx.layout.projectDir, NATIVE_OUT);
      rmSync(out, { recursive: true, force: true });
      mkdirSync(out, { recursive: true });
      copyFileSync(join(release, name), join(out, name));
    },
  );

  task(
    "cargo-test",
    { description: "Run the engine's Rust unit tests", dependsOn: "myna-generate", default: false },
    (ctx) => {
      const tested = ctx.exec("cargo", ["test", ...cargoArgs], cargoEnv);
      if (!tested.ok) ctx.exit(tested.exitCode, "cargo test failed");
    },
  );
};
