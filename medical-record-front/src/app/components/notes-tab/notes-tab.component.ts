import { Component, DestroyRef, OnInit, inject, input, output } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { Subject, catchError, debounceTime, distinctUntilChanged, merge, of, switchMap, tap } from 'rxjs';
import { NoteService } from '../../services/note.service';
import { MedicalNote, TableQuery } from '../../core/models';
import { errorMessage } from '../../core/http-utils';
import { sortIcon, toggleSort } from '../../core/table';

@Component({
  selector: 'app-notes-tab',
  standalone: true,
  imports: [FormsModule, ReactiveFormsModule, DatePipe],
  templateUrl: './notes-tab.component.html'
})
export class NotesTabComponent implements OnInit {
  recordId = input.required<number>();
  changed = output<void>();

  private api = inject(NoteService);
  private fb = inject(FormBuilder);
  private destroyRef = inject(DestroyRef);

  readonly sortIcon = sortIcon;
  query: TableQuery = { search: '', doctorId: '', sortBy: 'createdAt', direction: 'desc', page: 0, size: 50 };
  items: MedicalNote[] = [];
  loading = false;
  error = '';
  editingId: number | null = null;
  showForm = false;
  saving = false;

  form = this.fb.group({
    doctorId: [null as number | null, [Validators.required, Validators.min(1)]],
    consultationId: [null as number | null, Validators.min(1)],
    content: ['', [Validators.required, Validators.maxLength(4000)]]
  });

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

  openCreate(): void {
    this.editingId = null;
    this.form.reset({ doctorId: null, consultationId: null, content: '' });
    this.showForm = true;
  }

  openEdit(n: MedicalNote): void {
    this.editingId = n.id;
    this.form.reset({ doctorId: n.doctorId, consultationId: n.consultationId, content: n.content });
    this.showForm = true;
  }

  cancel(): void { this.showForm = false; this.editingId = null; }

  save(): void {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const v = this.form.getRawValue();
    const body = {
      doctorId: Number(v.doctorId),
      consultationId: v.consultationId ? Number(v.consultationId) : null,
      content: (v.content ?? '').trim()
    };
    this.saving = true;
    const request$ = this.editingId ? this.api.update(this.editingId, body) : this.api.create(this.recordId(), body);
    request$.subscribe({
      next: () => { this.saving = false; this.cancel(); this.reload$.next(); this.changed.emit(); },
      error: err => { this.error = errorMessage(err); this.saving = false; }
    });
  }

  remove(n: MedicalNote): void {
    if (!confirm('Delete this note?')) return;
    this.api.delete(n.id).subscribe({
      next: () => { this.reload$.next(); this.changed.emit(); },
      error: err => this.error = errorMessage(err)
    });
  }
}
