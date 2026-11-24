import {BrowserModule} from '@angular/platform-browser';
import {NgModule} from '@angular/core';

import {AppComponent} from './app.component';
import {FormsModule} from "@angular/forms";
import {TimersModule} from "./timers/timers.module";
import {TimersComponent} from "./timers/timers.component";
import {MatCardModule} from "@angular/material/card";
import {MatFormFieldModule} from "@angular/material/form-field";
import {MatSelectModule} from "@angular/material/select";

@NgModule({
    declarations: [
        AppComponent,
        TimersComponent
    ],
    imports: [
        BrowserModule,
        FormsModule,
        TimersModule,
        MatCardModule,
        MatFormFieldModule,
        MatSelectModule
    ],
    providers: [],
    bootstrap: [AppComponent]
})
export class AppModule {
}
