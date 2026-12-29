import { cleanFilters, defaults } from './advanced-search';
import { SearchToolbarComponent } from './search-toolbar.component';

describe('Event advanced search',()=>{
  it('keeps false availability and zero while removing empty inputs',()=>{
    expect(cleanFilters({keyword:'',available:'false',page:0,size:5,minCapacity:0})).toEqual({available:'false',page:0,size:5,minCapacity:0});
  });
  it('uses an allowed stable default sort for each tab',()=>{
    expect(defaults('events').sort).toBe('startDate,desc');
    expect(defaults('missions').sort).toBe('startTime,desc');
    expect(defaults('registrations').sort).toBe('registeredAt,desc');
    expect(defaults('applications').sort).toBe('appliedAt,desc');
  });
  it('resets the page and retains the chosen size on changing filters',()=>{
    const toolbar=new SearchToolbarComponent();
    toolbar.tab='events';toolbar.filters={page:3,size:20,keyword:'Tunis',sort:'title,asc'};
    toolbar.ngOnChanges();
    let result:unknown;
    toolbar.changed.subscribe(value=>result=value);
    toolbar.form.controls.keyword.setValue('Sfax',{emitEvent:false});
    toolbar.emit();
    expect(result).toEqual({keyword:'Sfax',sort:'title,asc',page:0,size:20});
    toolbar.filters={page:2,size:20,keyword:'Sfax',sort:'title,asc'};
    toolbar.ngOnChanges();
    result=undefined;
    toolbar.emit();
    expect(result).toBeUndefined();
    toolbar.reset();
    expect(result).toEqual({page:0,size:20,sort:'startDate,desc'});
    toolbar.ngOnDestroy();
  });
});
