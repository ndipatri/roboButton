use <Threaded/Thread_Library.scad>

$fn=25;

module topCap() {
    difference() {
        union() {
            cylinder(h=35, r=20.5);
            translate([0,0,10]) {
                cylinder(h=10, r=25);
            }
                     
            translate([0,0,0]) {
                trapezoidThread(
                    length=15, 		
                    pitch=3, 			
                    pitchRadius=22, 	
                    threadHeightToPitch=0.5,
                    profileRatio=0.5, 
                    threadAngle=20,			
                    RH=true, 				
                    clearance=0.1, 			
                    backlash=0.1, 			
                    stepsPerTurn=24,			
                    showVertices=false);  
            }          
        }

        // bottom cutout
        translate([0,0,-2]) {
            cylinder(h=40, r=16);
        }
        // top inner-cutout
        cylinder(h=40, r=18);
    }
    
    difference() {
        // switch plate
        translate([0,0,15]) {
            cylinder(h=5, r=18); 
        }   
        
        // Toggle cut-out
        cylinder(h=30, r=4);
    }
}

module bottomCap() {
    difference() {
        union() {
            cylinder(h=4, r=25);
           
            translate([0,0,4]) {
                trapezoidThread(
                    length=10, 		
                    pitch=3, 			
                    pitchRadius=22, 	
                    threadHeightToPitch=0.5,
                    profileRatio=0.5, 
                    threadAngle=20,			
                    RH=true, 				
                    clearance=0.1, 			
                    backlash=0.1, 			
                    stepsPerTurn=24,			
                    showVertices=false);      
            }
        }
        
        translate([0,0,3]) {
            cylinder(h=14, r=18);
        }
    }
}

module middle() {

        difference() {
            // switch mount base
            translate([-9,10,22]) {
                cube([17.5, 12.5, 12.5]);
            }  
            // switch mount base cutout
            translate([-8,10,23]) {
                cube([15.5, 9, 9.5]);
            }   
            // switch mount toggle/wire cutout
            translate([-6,10,21]) {
                cube([11.5, 9, 14]);
            }             
        }

        difference() {
            cylinder(h=130, r=25);
            cylinder(h=132, r=22);          
            
            // controller cutout
            translate([-21,-10,-5]) {
                cube([42, 20, 140]);
            }   
            
            // lower female threads
            translate([0,0,-2]) {
                trapezoidThread(
                    length=15, 		
                    pitch=3, 			
                    pitchRadius=23, 	
                    threadHeightToPitch=0.5,
                    profileRatio=0.5, 
                    threadAngle=20,			
                    RH=true, 				
                    clearance=0.1, 			
                    backlash=0.1, 			
                    stepsPerTurn=24,			
                    showVertices=false);      
            }   
            
            // upper female threads
            translate([0,0,118]) {
                trapezoidThread(
                    length=15, 		
                    pitch=3, 			
                    pitchRadius=23, 	
                    threadHeightToPitch=0.5,
                    profileRatio=0.5, 
                    threadAngle=20,			
                    RH=true, 				
                    clearance=0.1, 			
                    backlash=0.1, 			
                    stepsPerTurn=24,			
                    showVertices=false);      
            }     
        }
}

color("Green") {
    translate([0,0,160]) {
        topCap();
    }
}

color("Yellow") {
    bottomCap();
}

color("Purple") {
    translate([0,0,25]) {
        middle();
    }
}









 





