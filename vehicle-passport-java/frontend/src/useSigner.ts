import { useEffect, useState } from "react"
import { fetchIssuers } from "./chain"

// Shows which approved issuer the connected MetaMask account belongs to.
// The list of approved issuers now comes from the Java server (GET /api/issuers).
export function useSigner() {
  const [name, setName] = useState("Not connected")

  useEffect(() => {
    const eth = (window as any).ethereum
    if (!eth) return

    let issuers: Record<string, string> = {}

    const update = (accounts: string[]) => {
      const a = accounts?.[0]?.toLowerCase()
      if (!a) return setName("Not connected")
      const match = Object.keys(issuers).find((k) => k.toLowerCase() === a)
      setName(match ? issuers[match] : "Not an approved issuer")
    }

    fetchIssuers()
      .then((i) => {
        issuers = i
      })
      .catch(() => {})
      .then(() => eth.request({ method: "eth_requestAccounts" }))
      .then(update)
      .catch(() => {})

    eth.on?.("accountsChanged", update)
    return () => eth.removeListener?.("accountsChanged", update)
  }, [])

  return name
}
