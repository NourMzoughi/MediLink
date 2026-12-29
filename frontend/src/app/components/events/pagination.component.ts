import { CommonModule } from '@angular/common';
import { Component, Input, Output, EventEmitter } from '@angular/core';
import { SearchPage } from './advanced-search';
@Component({
  selector:'app-event-pagination',standalone:true,imports:[CommonModule],
  template:`<nav class="pager" aria-label="Pagination"><span>{{page.totalElements}} résultat(s) · Page {{page.totalPages?page.page+1:0}} / {{page.totalPages}}</span>
    <div><button class="btn btn-outline" [disabled]="page.first" (click)="go.emit(0)">Première</button>
      <button class="btn btn-outline" [disabled]="page.first" (click)="go.emit(page.page-1)">Précédente</button>
      <button class="btn btn-outline" [disabled]="page.last" (click)="go.emit(page.page+1)">Suivante</button>
      <button class="btn btn-outline" [disabled]="page.last" (click)="go.emit(page.totalPages-1)">Dernière</button></div>
    <label>Par page <select aria-label="Taille de page" (change)="size.emit(+$any($event.target).value)"><option *ngFor="let n of sizes" [value]="n" [selected]="n===page.size">{{n}}</option></select></label></nav>`,
  styles:[`.pager{display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap;padding:14px 0;color:var(--text-muted);font-size:13px}.pager div{display:flex;flex-wrap:wrap;gap:6px}.pager select{padding:6px;border-radius:6px;border:1px solid var(--border);background:white}`]
})
export class PaginationComponent { @Input({required:true}) page!: SearchPage<unknown>; @Output() go=new EventEmitter<number>(); @Output() size=new EventEmitter<number>(); readonly sizes=[5,10,20,50]; }
