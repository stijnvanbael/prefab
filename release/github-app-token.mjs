import { createSign } from 'node:crypto';

const { RELEASE_APP_ID: appId, RELEASE_APP_PRIVATE_KEY: privateKey,
    RELEASE_APP_INSTALLATION_ID: installationId, GITHUB_API_URL: apiUrl,
    GITHUB_REPOSITORY: repository } = process.env;

if (!appId || !privateKey || !/^\d+$/.test(installationId ?? '') || !apiUrl || !repository) {
    throw new Error('Missing GitHub App token configuration');
}

const now = Math.floor(Date.now() / 1000);
const encode = value => Buffer.from(JSON.stringify(value)).toString('base64url');
const payload = `${encode({ alg: 'RS256', typ: 'JWT' })}.${encode({ iat: now - 60, exp: now + 540, iss: appId })}`;
const signature = createSign('RSA-SHA256').update(payload).sign(privateKey, 'base64url');
const response = await fetch(`${apiUrl}/app/installations/${installationId}/access_tokens`, {
    method: 'POST',
    headers: {
        Authorization: `Bearer ${payload}.${signature}`,
        Accept: 'application/vnd.github+json',
        'X-GitHub-Api-Version': '2022-11-28',
        'Content-Type': 'application/json',
    },
    body: JSON.stringify({ repositories: [repository.split('/')[1]], permissions: { contents: 'write' } }),
});
if (!response.ok) {
    throw new Error(`Could not create GitHub App installation token: HTTP ${response.status}`);
}
const result = await response.json();
if (typeof result.token !== 'string' || !result.token.trim()) {
    throw new Error('GitHub returned an invalid installation token');
}
process.stdout.write(result.token);
