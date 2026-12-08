export type SharePermission = 'VIEW' | 'DOWNLOAD';
export type ShareType = 'USER' | 'LINK';

export interface UserProfile {
  id: number;
  email: string;
  fullName: string;
  avatarUrl: string | null;
  role: string;
  emailVerified: boolean;
  twoFactorEnabled: boolean;
  hasPassword: boolean;
  oauthProvider: string | null;
  storageQuotaBytes: number;
  storageUsedBytes: number;
  createdAt: string;
}

export interface AuthResponse {
  requiresTwoFactor: boolean;
  mfaToken: string | null;
  accessToken: string | null;
  refreshToken: string | null;
  expiresInSeconds: number;
  user: UserProfile | null;
}

export interface FolderItem {
  id: number;
  name: string;
  parentId: number | null;
  parentName: string | null;
  color: string | null;
  documentCount: number;
  subfolderCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface DocumentItem {
  id: number;
  originalFilename: string;
  displayName: string;
  mimeType: string;
  extension: string;
  sizeBytes: number;
  sha256Checksum: string;
  description: string | null;
  starred: boolean;
  previewable: boolean;
  folderId: number | null;
  folderName: string | null;
  storageProvider: string;
  createdAt: string;
  updatedAt: string;
}

export interface DocumentPage {
  items: DocumentItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface ActivityItem {
  id: number;
  action: string;
  documentId: number | null;
  documentName: string | null;
  folderId: number | null;
  details: string | null;
  ipAddress: string | null;
  createdAt: string;
}

export interface ActivityPage {
  items: ActivityItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface DashboardData {
  totalDocuments: number;
  totalFolders: number;
  totalActiveShares: number;
  storageUsedBytes: number;
  storageQuotaBytes: number;
  recentDocuments: DocumentItem[];
  recentActivity: ActivityItem[];
}

export interface ShareItem {
  id: number;
  documentId: number;
  documentName: string;
  documentExtension: string;
  documentMimeType: string;
  documentSizeBytes: number;
  sharedByName: string;
  sharedByEmail: string;
  sharedWithName: string | null;
  sharedWithEmail: string | null;
  shareType: ShareType;
  permission: SharePermission;
  shareToken: string | null;
  expiresAt: string | null;
  revoked: boolean;
  expired: boolean;
  active: boolean;
  accessCount: number;
  lastAccessedAt: string | null;
  createdAt: string;
}

export interface PublicShareInfo {
  documentName: string;
  extension: string;
  mimeType: string;
  sizeBytes: number;
  sharedByName: string;
  permission: SharePermission;
  previewable: boolean;
  expiresAt: string | null;
}

export interface PasskeySummary {
  id: number;
  label: string;
  transports: string;
  createdAt: string;
  lastUsedAt: string | null;
}
