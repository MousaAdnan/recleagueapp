import { useEffect, useState } from 'react';
import { fetchLeague, type LeagueInfo } from '../api';

let cached: Promise<LeagueInfo> | null = null;

/** Public league settings (name, whether guests may post), fetched once per page load. */
export function useLeague(): LeagueInfo | null {
  const [info, setInfo] = useState<LeagueInfo | null>(null);
  useEffect(() => {
    if (!cached) {
      cached = fetchLeague().catch((e) => {
        cached = null;
        throw e;
      });
    }
    let live = true;
    cached.then((v) => { if (live) setInfo(v); }).catch(() => {});
    return () => { live = false; };
  }, []);
  return info;
}
