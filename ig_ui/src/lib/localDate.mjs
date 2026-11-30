// Today's date as YYYY-MM-DD in the browser's own time zone. `toISOString()` gives the UTC date,
// which is already tomorrow on a US evening.
export function localDateString(date = new Date()) {
  const pad = (n) => String(n).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}
