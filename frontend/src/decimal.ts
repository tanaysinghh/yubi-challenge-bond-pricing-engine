const PLAIN = /^([+-]?)(\d*)(?:\.(\d*))?$/;

function parts(value: string): { sign: string; whole: string; fraction: string } | null {
  const match = PLAIN.exec(value.trim());
  if (!match || (match[2] === "" && (match[3] ?? "") === "")) {
    return null;
  }
  return { sign: match[1] === "-" ? "-" : "", whole: match[2], fraction: match[3] ?? "" };
}

function stripWholeZeros(whole: string): string {
  return whole.replace(/^0+(?=\d)/, "") || "0";
}

function signed(sign: string, text: string): string {
  return /^[0.]+$/.test(text) ? text : sign + text;
}

export function shiftDecimal(value: string, places: number): string | null {
  const parsed = parts(value);
  if (!parsed) {
    return null;
  }
  let digits = parsed.whole + parsed.fraction;
  let point = parsed.whole.length + places;
  if (point < 0) {
    digits = "0".repeat(-point) + digits;
    point = 0;
  }
  if (point > digits.length) {
    digits += "0".repeat(point - digits.length);
  }
  const whole = stripWholeZeros(digits.slice(0, point));
  const fraction = digits.slice(point).replace(/0+$/, "");
  return signed(parsed.sign, fraction ? `${whole}.${fraction}` : whole);
}

function increment(digits: string): string {
  const chars = digits.split("");
  for (let i = chars.length - 1; i >= 0; i--) {
    if (chars[i] !== "9") {
      chars[i] = String(Number(chars[i]) + 1);
      return chars.join("");
    }
    chars[i] = "0";
  }
  return "1" + chars.join("");
}

export function roundDecimal(value: string, places: number): string {
  const parsed = parts(value);
  if (!parsed) {
    return value;
  }
  const fraction = parsed.fraction.padEnd(places + 1, "0");
  const kept = (parsed.whole || "0") + fraction.slice(0, places);
  const digits = fraction.charAt(places) >= "5" ? increment(kept) : kept;
  const whole = stripWholeZeros(digits.slice(0, digits.length - places));
  const text = places > 0 ? `${whole}.${digits.slice(digits.length - places)}` : whole;
  return signed(parsed.sign, text);
}

export function percent(fraction: string, places: number): string {
  const shifted = shiftDecimal(fraction, 2);
  return shifted === null ? fraction : roundDecimal(shifted, places);
}
