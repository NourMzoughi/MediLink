import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { toParams } from '../core/http-utils';
import { MedicalNote, MedicalNoteRequest, Page, TableQuery } from '../core/models';

@Injectable({ providedIn: 'root' })
export class NoteService {
  private http = inject(HttpClient);
  private api = (environment.gateway + '/api/medical-records');

  byRecord(recordId: number, query: TableQuery): Observable<Page<MedicalNote>> {
    return this.http.get<Page<MedicalNote>>(`${this.api}/${recordId}/notes`, { params: toParams(query) });
  }

  create(recordId: number, body: MedicalNoteRequest): Observable<MedicalNote> {
    return this.http.post<MedicalNote>(`${this.api}/${recordId}/notes`, body);
  }

  update(id: number, body: MedicalNoteRequest): Observable<MedicalNote> {
    return this.http.put<MedicalNote>(`${this.api}/notes/${id}`, body);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.api}/notes/${id}`);
  }
}
