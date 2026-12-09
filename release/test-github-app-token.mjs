import assert from 'node:assert/strict';
import { generateKeyPairSync, createVerify } from 'node:crypto';
import { createServer } from 'node:http';
import { spawn } from 'node:child_process';
import { once } from 'node:events';

const { privateKey, publicKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
let requestCount = 0;
const server = createServer(async (request, response) => {
    let body = '';
    for await (const chunk of request) body += chunk;
    requestCount++;
    try {
        assert.equal(request.method, 'POST');
        assert.equal(request.url, '/app/installations/42/access_tokens');
        assert.deepEqual(JSON.parse(body), { repositories: ['prefab'], permissions: { contents: 'write' } });
        const [header, payload, signature] = request.headers.authorization.slice('Bearer '.length).split('.');
        assert.equal(JSON.parse(Buffer.from(header, 'base64url')).alg, 'RS256');
        const claims = JSON.parse(Buffer.from(payload, 'base64url'));
        assert.equal(claims.iss, '123');
        assert.ok(claims.iat <= Math.floor(Date.now() / 1000));
        assert.ok(claims.exp > Math.floor(Date.now() / 1000));
        assert.ok(createVerify('RSA-SHA256').update(`${header}.${payload}`).verify(publicKey, signature, 'base64url'));
        response.writeHead(requestCount === 1 ? 201 : 403, { 'Content-Type': 'application/json' });
        response.end(JSON.stringify(requestCount === 1 ? { token: 'test-token' } : { message: 'denied' }));
    } catch (error) {
        response.writeHead(500);
        response.end(error.message);
    }
});
server.listen(0, '127.0.0.1');
await once(server, 'listening');

async function runTokenScript() {
    const child = spawn(process.execPath, ['release/github-app-token.mjs'], {
        env: {
            ...process.env,
            RELEASE_APP_ID: '123',
            RELEASE_APP_PRIVATE_KEY: privateKey.export({ type: 'pkcs8', format: 'pem' }),
            RELEASE_APP_INSTALLATION_ID: '42',
            GITHUB_API_URL: `http://127.0.0.1:${server.address().port}`,
            GITHUB_REPOSITORY: 'owner/prefab',
        },
    });
    let stdout = '';
    let stderr = '';
    child.stdout.on('data', chunk => { stdout += chunk; });
    child.stderr.on('data', chunk => { stderr += chunk; });
    const [code] = await once(child, 'close');
    return { code, stdout, stderr };
}

try {
    const success = await runTokenScript();
    assert.equal(success.code, 0, success.stderr);
    assert.equal(success.stdout, 'test-token');
    const failure = await runTokenScript();
    assert.notEqual(failure.code, 0);
    assert.equal(failure.stdout, '');
    assert.match(failure.stderr, /HTTP 403/);
    assert.equal(requestCount, 2);
} finally {
    server.close();
}
