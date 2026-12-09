export async function navigateAuth(path: string) {
  if (import.meta.env.MODE === 'mock') {
    const { navigateMock } = await import('../mocks/navigation');
    await navigateMock(path);
    return;
  }
  location.href = path;
}
