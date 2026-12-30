import { HttpClient, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { toParams } from '../core/http-utils';
import {
  MedicalRecord, MedicalRecordDetails, MedicalRecordRequest, Page, RecordStatus, Stats, TableQuery
} from '../core/models';

@Injectable({ providedIn: 'root' })
export class MedicalRecordService {
  private http = inject(HttpClient);
  private api = (environment.gateway + '/api/medical-records');

  search(query: TableQuery): Observable<Page<MedicalRecord>> {
    return this.http.get<Page<MedicalRecord>>(this.api, { params: toParams(query) });
  }

  getById(id: number): Observable<MedicalRecord> {
    return this.http.get<MedicalRecord>(`${this.api}/${id}`);
  }

  getDetails(id: number): Observable<MedicalRecordDetails> {
    return this.http.get<MedicalRecordDetails>(`${this.api}/${id}/details`);
  }

  create(body: MedicalRecordRequest): Observable<MedicalRecord> {
    return this.http.post<MedicalRecord>(this.api, body);
  }

  update(id: number, body: MedicalRecordRequest): Observable<MedicalRecord> {
    return this.http.put<MedicalRecord>(`${this.api}/${id}`, body);
  }

  updateStatus(id: number, status: RecordStatus): Observable<MedicalRecord> {
    return this.http.patch<MedicalRecord>(`${this.api}/${id}/status`, { status });
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.api}/${id}`);
  }

  stats(): Observable<Stats> {
    return this.http.get<Stats>(`${this.api}/stats`);
  }

  /** format = 'pdf' | 'excel' ; uses the same filters / sort as the table. */
  exportList(format: 'pdf' | 'excel', query: Partial<TableQuery>): Observable<HttpResponse<Blob>> {
    const { page, size, ...filters } = query;
    return this.http.get(`${this.api}/export/${format}`, {
      params: toParams(filters), responseType: 'blob', observe: 'response'
    });
  }

  exportRecordPdf(id: number): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.api}/${id}/export/pdf`, { responseType: 'blob', observe: 'response' });
  }
}
