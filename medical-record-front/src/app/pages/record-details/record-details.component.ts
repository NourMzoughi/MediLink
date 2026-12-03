import { Component, OnInit, inject, input } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MedicalRecordService } from '../../services/medical-record.service';
import { MedicalRecordDetails } from '../../core/models';
import { errorMessage, saveBlob } from '../../core/http-utils';
import { HistoryTabComponent } from '../../components/history-tab/history-tab.component';
import { DocumentsTabComponent } from '../../components/documents-tab/documents-tab.component';
import { NotesTabComponent } from '../../components/notes-tab/notes-tab.component';

type Tab = 'history' | 'documents' | 'notes';

@Component({
  selector: 'app-record-details',
  standalone: true,
  imports: [RouterLink, DatePipe, HistoryTabComponent, DocumentsTabComponent, NotesTabComponent],
  templateUrl: './record-details.component.html'
})
export class RecordDetailsComponent implements OnInit {
  id = input.required<string>();

  private api = inject(MedicalRecordService);

  details: MedicalRecordDetails | null = null;
  tab: Tab = 'history';
  error = '';
  exporting = false;

  ngOnInit(): void {
    this.load();
  }

  /** Reloads the joined view (record + children + patient from user-service). */
  load(): void {
    this.api.getDetails(+this.id()).subscribe({
      next: d => { this.details = d; this.error = ''; },
      error: err => this.error = errorMessage(err)
    });
  }

  exportPdf(): void {
    this.exporting = true;
    this.api.exportRecordPdf(+this.id()).subscribe({
      next: res => { saveBlob(res, `medical-record-${this.id()}.pdf`); this.exporting = false; },
      error: err => { this.error = errorMessage(err); this.exporting = false; }
    });
  }
}
