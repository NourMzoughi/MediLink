import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { toParams } from '../core/http-utils';
import { MedicalHistory, MedicalHistoryRequest, Page, TableQuery } from '../core/models';

@Injectable({ providedIn: 'root' })
export class HistoryService {
  private http = inject(HttpClient);
  private api = (environment.gateway + '/api/medical-records');

  byRecord(recordId: number, query: TableQuery): Observable<Page<MedicalHistory>> {
    return this.http.get<Page<MedicalHistory>>(`${this.api}/${recordId}/histories`, { params: toParams(query) });
  }

  create(recordId: number, body: MedicalHistoryRequest): Observable<MedicalHistory> {
    return this.http.post<MedicalHistory>(`${this.api}/${recordId}/histories`, body);
  }

  update(id: number, body: MedicalHistoryRequest): Observable<MedicalHistory> {
    return this.http.put<MedicalHistory>(`${this.api}/histories/${id}`, body);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.api}/histories/${id}`);
  }
}
