import { AfterViewChecked, Component, ElementRef, ViewChild, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ChatbotService } from '../../services/chatbot.service';
import { ChatMessage } from '../../core/models';
import { errorMessage } from '../../core/http-utils';

interface UiMessage extends ChatMessage {
  tools?: string[];
  error?: boolean;
}

@Component({
  selector: 'app-chatbot-widget',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './chatbot-widget.component.html',
  styleUrl: './chatbot-widget.component.css'
})
export class ChatbotWidgetComponent implements AfterViewChecked {
  private api = inject(ChatbotService);

  @ViewChild('scroller') scroller?: ElementRef<HTMLDivElement>;

  open = false;
  input = '';
  sending = false;
  messages: UiMessage[] = [{
    role: 'assistant',
    content: 'Hello! I am the MediLink assistant. I can look up medical records, antecedents, documents and ' +
      'doctor notes for you (fictitious data). Try one of the suggestions below.'
  }];
  readonly suggestions = [
    'Which patients have diabetes in their history?',
    'Summarize medical record #1',
    'Show the statistics of the module',
    'List the lab results documents'
  ];

  private renderedCount = 0;

  /** Auto-scroll only when a new message (or the typing indicator) appears. */
  ngAfterViewChecked(): void {
    const count = this.messages.length + (this.sending ? 1 : 0);
    const el = this.scroller?.nativeElement;
    if (el && count !== this.renderedCount) {
      el.scrollTop = el.scrollHeight;
      this.renderedCount = count;
    }
  }

  send(text = this.input): void {
    const message = text.trim();
    if (!message || this.sending) return;
    // history = previous turns only (the welcome message and errors are not sent)
    const history: ChatMessage[] = this.messages.slice(1)
      .filter(m => !m.error)
      .map(({ role, content }) => ({ role, content }));
    this.messages.push({ role: 'user', content: message });
    this.input = '';
    this.sending = true;
    this.api.ask(message, history).subscribe({
      next: res => {
        this.messages.push({ role: 'assistant', content: res.reply, tools: res.toolsUsed });
        this.sending = false;
      },
      error: err => {
        this.messages.push({ role: 'assistant', content: errorMessage(err), error: true });
        this.sending = false;
      }
    });
  }

  reset(): void {
    this.messages = this.messages.slice(0, 1);
  }

  /** Unique tool names, for the "looked up" hint under an answer. */
  uniqueTools(tools: string[] = []): string {
    return [...new Set(tools)].map(t => t.replace(/_/g, ' ')).join(', ');
  }
}
