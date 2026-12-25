const COMMON_PASSWORDS = new Set([
  '1234567890',
  '12345678910',
  '0123456789',
  '1111111111',
  '0000000000',
  '9876543210',
  'password12',
  'password123',
  'password1234',
  'passw0rd123',
  'qwertyuiop',
  'qwerty1234',
  'qwerty12345',
  'asdfghjkl1',
  '1q2w3e4r5t',
  'iloveyou12',
  'welcome123',
  'abcdefghij',
  'abcd123456',
  'admin12345',
  'letmein123',
  'cricket123',
  'cricket1234',
  'sachin1234',
  'india12345',
  'football12',
  'changeme12',
  'bolibazz12',
  'bolibazz123',
]);

export interface PasswordCheckResult {
  valid: boolean;
  label: string;
}

/** Mirrors server `Passwords.check`: 10–72 UTF-8 bytes, >2 distinct chars, no username substring, not common. */
export function validatePasswordClient(
  password: string,
  options?: { username?: string | null; currentPassword?: string | null },
): PasswordCheckResult {
  if (password.length < 10) {
    return { valid: false, label: `${password.length} of at least 10 characters` };
  }
  const byteLength = new TextEncoder().encode(password).length;
  if (byteLength > 72) {
    return { valid: false, label: 'Password must be at most 72 bytes' };
  }
  const lower = password.toLowerCase();
  if (new Set(lower).size <= 2) {
    return { valid: false, label: 'Use at least 3 different characters' };
  }
  const username = options?.username?.trim();
  if (username && lower.includes(username.toLowerCase())) {
    return { valid: false, label: `Cannot contain your username (${username})` };
  }
  if (COMMON_PASSWORDS.has(lower)) {
    return { valid: false, label: 'Too easy to guess — try a short phrase' };
  }
  if (options?.currentPassword && password === options.currentPassword) {
    return { valid: false, label: 'Must differ from your current password' };
  }
  return { valid: true, label: `${password.length} characters` };
}
