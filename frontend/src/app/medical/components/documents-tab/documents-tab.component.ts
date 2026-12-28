import { Component, DestroyRef, OnInit, inject, input, output } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Subject, catchError, debounceTime, distinctUntilChanged, merge, of, switchMap, tap } from 'rxjs';
import { DocumentService } from '../../services/document.service';
import { DOCUMENT_TYPES, DocumentType, MedicalDocument, TableQuery } from '../../core/models';
import { errorMessage, saveBlob } from '../../core/http-utils';
import { sortIcon, toggleSort } from '../../core/table';

@Component({
  selector: 'app-documents-tab',
  standalone: true,
  imports: [FormsModule, DatePipe],
  templateUrl: './documents-tab.component.html'
})
export class DocumentsTabComponent implements OnInit {
  recordId = input.required<number>();
  changed = output<void>();

  private api = inject(DocumentService);
  private destroyRef = inject(DestroyRef);

  readonly types = DOCUMENT_TYPES;
  readonly sortIcon = sortIcon;
  query: TableQuery = { search: '', type: '', sortBy: 'uploadedAt', direction: 'desc', page: 0, size: 50 };
  items: MedicalDocument[] = [];
  loading = false;
  error = '';

  // upload form
  showUpload = false;
  file: File | null = null;
  uploadType: DocumentType = 'REPORT';
  uploadName = '';
  uploading = false;

  // inline edit
  editingId: number | null = null;
  editType: DocumentType = 'OTHER';
  editName = '';

  private search$ = new Subject<string>();
  private reload$ = new Subject<void>();

  ngOnInit(): void {
    merge(
      this.search$.pipe(debounceTime(300), distinctUntilChanged(), tap(s => this.query.search = s.trim())),
      this.reload$
    ).pipe(
      tap(() => this.loading = true),
      switchMap(() => this.api.byRecord(this.recordId(), this.query).pipe(
        catchError(err => { this.error = errorMessage(err); return of(null); }))),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(page => {
      this.loading = false;
      if (page) { this.items = page.content; this.error = ''; }
    });
    this.reload$.next();
  }

  onSearch(text: string): void { this.search$.next(text); }
  onFilterChange(): void { this.reload$.next(); }

  sort(field: string): void {
    toggleSort(this.query, field);
    this.reload$.next();
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.file = input.files?.[0] ?? null;
  }

  upload(): void {
    if (!this.file) { this.error = 'Choose a file first'; return; }
    this.uploading = true;
    this.api.upload(this.recordId(), this.file, this.uploadType, this.uploadName.trim() || undefined).subscribe({
      next: () => {
        this.uploading = false;
        this.showUpload = false;
        this.file = null;
        this.uploadName = '';
        this.reload$.next();
        this.changed.emit();
      },
      error: err => { this.error = errorMessage(err); this.uploading = false; }
    });
  }

  startEdit(d: MedicalDocument): void {
    this.editingId = d.id;
    this.editType = d.documentType;
    this.editName = d.fileName;
  }

  saveEdit(d: MedicalDocument): void {
    if (!this.editName.trim()) { this.error = 'File name is required'; return; }
    this.api.update(d.id, { documentType: this.editType, fileName: this.editName.trim() }).subscribe({
      next: updated => { Object.assign(d, updated); this.editingId = null; },
      error: err => this.error = errorMessage(err)
    });
  }

  download(d: MedicalDocument): void {
    this.api.download(d.id).subscribe({
      next: res => saveBlob(res, d.fileName),
      error: err => this.error = errorMessage(err)
    });
  }

  remove(d: MedicalDocument): void {
    if (!confirm(`Delete document "${d.fileName}"?`)) return;
    this.api.delete(d.id).subscribe({
      next: () => { this.reload$.next(); this.changed.emit(); },
      error: err => this.error = errorMessage(err)
    });
  }

  size(bytes: number | null): string {
    if (!bytes) return '—';
    return bytes < 1024 * 1024 ? `${(bytes / 1024).toFixed(1)} KB` : `${(bytes / 1024 / 1024).toFixed(1)} MB`;
  }
}
