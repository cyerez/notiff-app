// Makes a "شاخ گاو" Pro unlock code for a Google account email.
//
//   node tools/pro-code.js someone@gmail.com [path/to/private.pem]
//
// The private key is NOT in this repo (default: ../pro-key/private.pem next to the repo folder).
// Keep it safe: whoever has it can make codes. The app holds only the public key (classify/Pro.kt).
const crypto = require("crypto");
const fs = require("fs");
const path = require("path");

const email = (process.argv[2] || "").trim().toLowerCase();
if (!email || !email.includes("@")) {
  console.error("usage: node tools/pro-code.js email@gmail.com [private.pem]");
  process.exit(1);
}
const keyPath = process.argv[3] || path.join(__dirname, "..", "..", "pro-key", "private.pem");
const key = fs.readFileSync(keyPath, "utf8");
const sig = crypto.sign("sha256", Buffer.from("shakhegav-pro:v1:" + email, "utf8"), { key, dsaEncoding: "ieee-p1363" });
const code = sig.toString("base64url");
console.log(code);
