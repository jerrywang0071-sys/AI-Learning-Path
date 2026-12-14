import { randomBytes } from 'node:crypto'
import { mkdirSync, writeFileSync } from 'node:fs'

const dir = new URL('../backend/data/', import.meta.url)
const file = new URL('dev-secrets.properties', dir)
mkdirSync(dir, { recursive: true, mode: 0o700 })

// Spring's dev profile imports this file from the backend working directory.
// Never replace the encryption key used by an existing database.
try {
  const contents = ['APP_JWT_SECRET', 'APP_ENCRYPTION_KEY']
    .map(name => `${name}=${randomBytes(32).toString('hex')}\n`)
    .join('')
  writeFileSync(file, contents, { flag: 'wx', mode: 0o600 })
  console.log('Created backend/data/dev-secrets.properties. Keep it private and back it up with your database.')
} catch (error) {
  if (error.code !== 'EEXIST') throw error
  console.log('Kept the existing backend/data/dev-secrets.properties.')
}
