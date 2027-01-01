/**
 * Constant-time Bearer token verification using Web Crypto SHA-256 + timingSafeEqual.
 * Hashing both values first avoids leaking token length through timing differences.
 */
export async function verifyBearerToken(
  authHeader: string | null,
  expectedToken: string | undefined
): Promise<boolean> {
  if (!authHeader || !expectedToken) {
    return false;
  }

  const match = /^Bearer\s+(.+)$/i.exec(authHeader.trim());
  if (!match) {
    return false;
  }

  const provided = match[1].trim();
  if (!provided) {
    return false;
  }

  const encoder = new TextEncoder();
  const [providedHash, expectedHash] = await Promise.all([
    crypto.subtle.digest("SHA-256", encoder.encode(provided)),
    crypto.subtle.digest("SHA-256", encoder.encode(expectedToken)),
  ]);

  return crypto.subtle.timingSafeEqual(providedHash, expectedHash);
}
