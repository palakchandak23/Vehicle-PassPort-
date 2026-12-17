import { ethers } from "ethers"

/*
 * Java full-stack version.
 *
 * The exported functions keep the SAME names and the SAME return shapes as the
 * old blockchain version, so App.tsx did not need a single change.
 * Instead of talking to a smart contract, they now call the Spring Boot REST
 * API (/api/...). MetaMask is still used: the issuer SIGNS a message and the
 * Java server verifies that signature before it appends the record.
 */

// Same origin: Spring Boot serves the UI and the API on one port.
// (During `npm run dev`, vite proxies /api to http://localhost:8080 - see vite.config.ts)
const API = "/api"

const vinHash = (vin: string) => ethers.keccak256(ethers.toUtf8Bytes(vin))
const evidenceHashOf = (text: string) => ethers.keccak256(ethers.toUtf8Bytes(text))

async function call(path: string, init?: RequestInit) {
  const r = await fetch(`${API}${path}`, init)
  let body: any = null
  try {
    body = await r.json()
  } catch {
    /* response had no JSON body */
  }
  if (!r.ok) {
    const err: any = new Error(body?.error || `Request failed (${r.status})`)
    err.reason = body?.error
    throw err
  }
  return body
}

async function getSigner() {
  const eth = (window as any).ethereum
  if (!eth) throw new Error("MetaMask not found")
  const provider = new ethers.BrowserProvider(eth)
  return provider.getSigner()
}

// These two builders MUST produce exactly the same text as SignedMessages.java on the server.
const readingMessage = (m: { vinHash: string; km: number; evidenceHash: string; issuedAt: number }) =>
  [
    "Vehicle Passport: add reading",
    `vinHash: ${m.vinHash}`,
    `km: ${m.km}`,
    `evidenceHash: ${m.evidenceHash}`,
    `issuedAt: ${m.issuedAt}`,
  ].join("\n")

const correctionMessage = (m: {
  vinHash: string
  originalIndex: number
  km: number
  evidenceHash: string
  issuedAt: number
}) =>
  [
    "Vehicle Passport: add correction",
    `vinHash: ${m.vinHash}`,
    `originalIndex: ${m.originalIndex}`,
    `km: ${m.km}`,
    `evidenceHash: ${m.evidenceHash}`,
    `issuedAt: ${m.issuedAt}`,
  ].join("\n")

export async function fetchIssuers(): Promise<Record<string, string>> {
  return call("/issuers")
}

export async function readTimeline(vin: string) {
  // Only the hash of the VIN is sent to the server, never the VIN itself.
  return call(`/timeline/${vinHash(vin)}`)
}

export async function addReadingOnChain(vin: string, km: number, evidenceText: string) {
  const signer = await getSigner()
  const body = {
    vinHash: vinHash(vin),
    km,
    evidenceHash: evidenceHashOf(evidenceText),
    issuedAt: Math.floor(Date.now() / 1000),
  }
  const signature = await signer.signMessage(readingMessage(body))
  const res = await call("/records", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ ...body, signature }),
  })
  return res.txHash as string
}

export async function analyze(vin: string) {
  const r = await fetch(`${API}/analyze/${vin}`)
  if (!r.ok) throw new Error("agent error")
  return r.json()
}

export async function verifyIntegrity(vin: string) {
  const rows = await readTimeline(vin)
  let max = 0
  let flagOk = 0
  let hashOk = 0
  rows.forEach((e: any) => {
    const expectedFlag = !e.isCorrection && e.km < max
    if (!e.isCorrection && !expectedFlag) max = e.km
    if (e.isCorrection || expectedFlag === e.flagged) flagOk++
    const seedHash = ethers.keccak256(ethers.toUtf8Bytes(`${vin}-${e.km}-evidence`))
    if (seedHash === e.evidenceHash) hashOk++
  })
  return { total: rows.length, flagOk, hashOk }
}

export async function addCorrectionOnChain(vin: string, originalIndex: number, km: number, evidenceText: string) {
  const signer = await getSigner()
  const body = {
    vinHash: vinHash(vin),
    originalIndex,
    km,
    evidenceHash: evidenceHashOf(evidenceText),
    issuedAt: Math.floor(Date.now() / 1000),
  }
  const signature = await signer.signMessage(correctionMessage(body))
  const res = await call("/corrections", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ ...body, signature }),
  })
  return res.txHash as string
}
