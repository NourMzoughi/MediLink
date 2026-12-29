export type RecordStatus = 'ACTIVE' | 'ARCHIVED' | 'CLOSED';
export type DocumentType = 'PRESCRIPTION' | 'LAB_RESULT' | 'IMAGING' | 'REPORT' | 'CERTIFICATE' | 'OTHER';

export const RECORD_STATUSES: RecordStatus[] = ['ACTIVE', 'ARCHIVED', 'CLOSED'];
export const DOCUMENT_TYPES: DocumentType[] = ['PRESCRIPTION', 'LAB_RESULT', 'IMAGING', 'REPORT', 'CERTIFICATE', 'OTHER'];

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface PersonInfo {
  id: number;
  fullName: string;
  email: string | null;
  available: boolean;
}

export interface MedicalRecord {
  id: number;
  patientId: number;
  createdAt: string;
  updatedAt: string;
  status: RecordStatus;
  historyCount: number;
  documentCount: number;
  noteCount: number;
}

export interface MedicalRecordRequest {
  patientId: number;
  status: RecordStatus;
}

export interface MedicalHistory {
  id: number;
  recordId: number;
  patientId: number;
  conditionName: string;
  description: string | null;
  diagnosedAt: string | null;
}

export interface MedicalHistoryRequest {
  conditionName: string;
  description: string | null;
  diagnosedAt: string | null;
}

export interface MedicalDocument {
  id: number;
  recordId: number;
  patientId: number;
  documentType: DocumentType;
  fileName: string;
  storageKey: string | null;
  contentType: string | null;
  fileSize: number | null;
  uploadedAt: string;
  hasFile: boolean;
}

export interface MedicalDocumentRequest {
  documentType: DocumentType;
  fileName: string;
}

export interface MedicalNote {
  id: number;
  recordId: number;
  patientId: number;
  consultationId: number | null;
  doctorId: number;
  content: string;
  createdAt: string;
}

export interface MedicalNoteRequest {
  consultationId: number | null;
  doctorId: number;
  content: string;
}

export interface MedicalRecordDetails {
  id: number;
  patientId: number;
  patient: PersonInfo | null;
  createdAt: string;
  updatedAt: string;
  status: RecordStatus;
  histories: MedicalHistory[];
  documents: MedicalDocument[];
  notes: MedicalNote[];
}

export interface LabelCount {
  label: string;
  count: number;
}

export interface Stats {
  totalRecords: number;
  totalHistories: number;
  totalDocuments: number;
  totalNotes: number;
  distinctPatients: number;
  averageHistoriesPerRecord: number;
  recordsByStatus: Record<string, number>;
  recordsPerMonth: LabelCount[];
  topConditions: LabelCount[];
  documentsByType: Record<string, number>;
  notesPerDoctor: LabelCount[];
}

export interface ChatMessage {
  role: 'user' | 'assistant';
  content: string;
}

export interface ChatResponse {
  reply: string;
  toolsUsed: string[];
}

/** Query state shared by every searchable / sortable table. */
export interface TableQuery {
  search: string;
  sortBy: string;
  direction: 'asc' | 'desc';
  page: number;
  size: number;
  doctorId?: number | string | null;
  status?: string;
  type?: string;
  from?: string;
  to?: string;
  [filter: string]: string | number | null | undefined;
}
