import { HttpClient, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { toParams } from '../core/http-utils';
import { DocumentType, MedicalDocument, MedicalDocumentRequest, Page, TableQuery } from '../core/models';

@Injectable({ providedIn: 'root' })
export class DocumentService {
  private http = inject(HttpClient);
  private api = (environment.gateway + '/api/medical-records');

  byRecord(recordId: number, query: TableQuery): Observable<Page<MedicalDocument>> {
    return this.http.get<Page<MedicalDocument>>(`${this.api}/${recordId}/documents`, { params: toParams(query) });
  }

  create(recordId: number, body: MedicalDocumentRequest): Observable<MedicalDocument> {
    return this.http.post<MedicalDocument>(`${this.api}/${recordId}/documents`, body);
  }

  upload(recordId: number, file: File, documentType: DocumentType, fileName?: string): Observable<MedicalDocument> {
    const form = new FormData();
    form.append('file', file);
    const params = toParams({ documentType, fileName });
    return this.http.post<MedicalDocument>(`${this.api}/${recordId}/documents/upload`, form, { params });
  }

  update(id: number, body: MedicalDocumentRequest): Observable<MedicalDocument> {
    return this.http.put<MedicalDocument>(`${this.api}/documents/${id}`, body);
  }

  download(id: number): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.api}/documents/${id}/download`, { responseType: 'blob', observe: 'response' });
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.api}/documents/${id}`);
  }
}
