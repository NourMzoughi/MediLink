import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ChatMessage, ChatResponse } from '../core/models';

/** The Groq key never reaches the browser: the backend calls Groq. */
@Injectable({ providedIn: 'root' })
export class ChatbotService {
  private http = inject(HttpClient);

  ask(message: string, history: ChatMessage[]): Observable<ChatResponse> {
    return this.http.post<ChatResponse>(`${(environment.gateway + '/api/medical-records')}/chatbot`, { message, history });
  }
}
