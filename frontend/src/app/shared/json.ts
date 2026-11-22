/** Formatiert einen JSON-String aus dem Backend lesbar; ungültiges JSON bleibt unverändert. */
export function prettyJson(value: string | null | undefined): string {
  if (!value) {
    return '';
  }
  try {
    return JSON.stringify(JSON.parse(value), null, 1);
  } catch {
    return value;
  }
}
