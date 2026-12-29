// Entry point for the CDK CLI (see cdk.json): runs the Java CDK app through the Gradle wrapper.
// Written in Node because the CDK CLI already needs Node, and this works the same on macOS,
// Linux and Windows (cmd, PowerShell), unlike a "./gradlew ..." command in cdk.json.
import { spawnSync } from "node:child_process";

const windows = process.platform === "win32";
const result = spawnSync(
  windows ? "gradlew.bat" : "./gradlew",
  [":infra:run", "--quiet", "--console=plain", "--no-configuration-cache"],
  { stdio: "inherit", shell: windows },
);
process.exit(result.status ?? 1);
