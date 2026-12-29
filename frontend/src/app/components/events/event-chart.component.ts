import { CommonModule } from '@angular/common';
import { AfterViewInit, Component, ElementRef, Input, NgZone, OnChanges, OnDestroy, ViewChild } from '@angular/core';
import Chart from 'chart.js/auto';
import { ChartType } from 'chart.js';
@Component({selector:'app-event-chart',standalone:true,imports:[CommonModule],
template:`<article class="chart-card"><h3>{{title}}</h3><div class="canvas"><canvas #chart role="img" [attr.aria-label]="title"></canvas><p *ngIf="!points.length">Aucune donnée pour cette période.</p></div>
<details><summary>Données du graphique</summary><table><thead><tr><th>Libellé</th><th>Valeur</th></tr></thead><tbody><tr *ngFor="let p of points"><td>{{p.label}}</td><td>{{p.value | number:'1.0-2'}}</td></tr></tbody></table></details></article>`,
styles:[`.chart-card{background:white;border:1px solid var(--border);border-radius:14px;padding:18px;min-width:0;height:100%}h3{font-size:1rem;color:#243d5b;margin-bottom:12px}.canvas{height:250px;position:relative}.canvas p{position:absolute;inset:40% 0;text-align:center;color:#62758a}details{margin-top:12px;color:#51677e;font-size:.8rem}summary{cursor:pointer}table{width:100%;text-align:left}td,th{padding:4px;overflow-wrap:anywhere}`]
})
export class EventChartComponent implements AfterViewInit,OnChanges,OnDestroy {
  @Input() title=''; @Input() points:{label:string;value:number}[]=[]; @Input() type:ChartType='bar'; @Input() horizontal=false;
  @ViewChild('chart') canvas?:ElementRef<HTMLCanvasElement>; private chart?:Chart;
  constructor(private zone:NgZone){}
  ngAfterViewInit(){this.render();}
  ngOnChanges(){this.render();}
  private render(){
    if(!this.canvas)return;this.zone.runOutsideAngular(()=>{this.chart?.destroy();
    const colors=['#236bc7','#0b9f9a','#e6a23c','#885ac4','#e06b70','#50a0db','#52788b','#81bf80'];
    this.chart=new Chart(this.canvas!.nativeElement,{
      type:this.type,data:{labels:this.points.map(p=>p.label),datasets:[{label:this.title,data:this.points.map(p=>p.value),
        backgroundColor:this.type==='line'?'#236bc733':this.points.map((_,i)=>colors[i%colors.length]),borderColor:'#236bc7',borderWidth:1,tension:.25,fill:this.type==='line'}]},
      options:{responsive:true,maintainAspectRatio:false,animation:false,indexAxis:this.horizontal?'y':'x',plugins:{legend:{display:this.type==='doughnut',position:'bottom'}},
        scales:this.type==='doughnut'?undefined:{[this.horizontal?'x':'y']:{beginAtZero:true}}}
    });});
  }
  ngOnDestroy(){this.zone.runOutsideAngular(()=>this.chart?.destroy());}
}
