export function verificationFolder(suite: string, project?: string, attempt?: number): string;
export function workspaceRelative(file: string): string;
export function evidenceHashes(testPath: string): Record<string, string>;
export function referenceProvenance(id: string): {
  id: string;
  reference: string;
  referenceSha256: string | null;
  source: string;
  sourceSha256: string | null;
  manifest: string;
  manifestSha256: string | null;
} | null;
