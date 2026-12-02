// Makes "شاخ گاو" Pro unlock codes.
//
//   node tools/pro-code.js someone@gmail.com [path/to/private.pem]      a code for that Google account email
//   node tools/pro-code.js --license REZA01 [path/to/private.pem]       a license key "SGPRO-REZA01-..." (any phone;
//                                                                       the id says who it was given to)
//
// The private key is NOT in this repo (default: ../pro-key/private.pem next to the repo folder).
// Keep it safe: whoever has it can make codes. The app holds only the public key (classify/Pro.kt).
const crypto = require("crypto");
const fs = require("fs");
const path = require("path");

const args = process.argv.slice(2);
const isLicense = args[0] === "--license";
const target = (isLicense ? args[1] : args[0]) || "";
const keyPath = (isLicense ? args[2] : args[1]) || path.join(__dirname, "..", "..", "pro-key", "private.pem");
const key = fs.readFileSync(keyPath, "utf8");
const sign = (msg) => crypto.sign("sha256", Buffer.from(msg, "utf8"), { key, dsaEncoding: "ieee-p1363" }).toString("base64url");

if (isLicense) {
  const id = target.toUpperCase();
  if (!/^[A-Z0-9]{2,20}$/.test(id)) { console.error("usage: node tools/pro-code.js --license ID   (2-20 letters/digits)"); process.exit(1); }
  console.log("SGPRO-" + id + "-" + sign("shakhegav-pro:license:v1:" + id));
} else {
  const email = target.trim().toLowerCase();
  if (!email.includes("@")) { console.error("usage: node tools/pro-code.js email@gmail.com"); process.exit(1); }
  console.log(sign("shakhegav-pro:v1:" + email));
}
