import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ChatMessage, ChatResponse, MedicalHistory, Page } from '../core/models';

const fold = (s: string) => s.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');
const diabetes = /\b(?:diabet(?:es?|ics?|iques?)|diabtic)\b/;

/** The Groq key never reaches the browser: the backend calls Groq. */
@Injectable({ providedIn: 'root' })
export class ChatbotService {
  private http = inject(HttpClient);

  ask(message: string, history: ChatMessage[]): Observable<ChatResponse> {
    const api = environment.gateway + '/api/medical-records';
    const q = fold(message.trim());
    // Simple list requests can be answered directly without sending records to a model.
    const byCondition = diabetes.test(q) && /\bpatients?\b/.test(q)
      && /^(which|do |d u |list|show|quels?|liste|affiche|est-ce|as.tu|y a)/.test(q)
      && !/\d|\b(and|or|not|without|et|ou|sans|pas|non|type)\b/.test(q);
    const list = /^(what (?:do |does )?(?:the )?patients? (?:in (?:the )?list )?have|(?:list|show) (?:all )?patient conditions|quels sont les antecedents des patients)\s*[?.!]*$/.test(q);
    if (byCondition || list) {
      const fr = /^(quel|liste|affiche|est-ce|as.tu|y a)/.test(q);
      return this.http.get<Page<MedicalHistory>>(api + '/histories', {
        params: { search: byCondition ? 'diab' : '', size: 200, sortBy: 'id', direction: 'asc' }
      }).pipe(map(page => {
        const rows = page.content.filter(h => !byCondition || diabetes.test(fold(h.conditionName)));
        const lines = rows.map(h => `Patient #${h.patientId} · ${fr ? 'Dossier' : 'Record'} #${h.recordId} : ${h.conditionName}`);
        if (page.totalPages > 1) lines.push(fr ? 'Résultats partiels (200 entrées examinées).' : 'Partial results (200 entries checked).');
        return { reply: lines.join('\n') || (fr ? 'Aucun antécédent correspondant.' : 'No matching history entries.'),
          toolsUsed: [byCondition ? 'search_history_by_condition' : 'list_histories'] };
      }));
    }
    return this.http.post<ChatResponse>(api + '/chatbot', { message, history });
  }
}
