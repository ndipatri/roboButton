use <Threaded/Thread_Library.scad>

$fn=75;

module ignitionCap() {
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


module upperMiddle() {

        difference() {
            cylinder(h=130, r=25);
            cylinder(h=132, r=22);            
            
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

module lowerMiddle() {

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
            cylinder(h=132, r=21); 
            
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
        }
        
        difference() {
            // upper male threads
            translate([0,0,126]) {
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
                         
            // top cutout
            translate([0,0,120]) {
                cylinder(h=30, r=18);          
            } 
        }
}

module lightCapBody() {
    difference() {
        union() {
            // upper male threads
            translate([0,0,11]) {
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
            
             // lower male threads
            translate([0,0,-4]) {
                trapezoidThread(
                    length=15, 		
                    pitch=3, 			
                    pitchRadius=28, 	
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
        
        // cable passthrough
        translate([0,0,-5]) {
            cylinder(h=30, r=12);
        }
        
        // LED cutout
        translate([0,0,-17]) {
            cylinder(h=20, r=22.25);
        }  
    }
}

module lightCapLid() {
    
    difference() {
        union() {
            difference() {     
          
                // body
                cylinder(h=20, r=32);
        
                 // female threads
                trapezoidThread(
                    length=23, 		
                    pitch=3, 			
                    pitchRadius=28, 	
                    threadHeightToPitch=0.5,
                    profileRatio=0.5, 
                    threadAngle=20,			
                    RH=true, 				
                    clearance=0.1, 			
                    backlash=0.1, 			
                    stepsPerTurn=24,			
                    showVertices=false);   
        
                // cutout
                translate([0,0,-5]) {
                    cylinder(h=30, r=28);
                }  
            }
            
            // cover
            cylinder(h=1, r=32);  
        }
        
        // cable passthrough
        translate([0,0,-5]) {
            cylinder(h=30, r=12);
        }  
    }      
}


//color("Green") {
//    translate([0,0,310]) {
//        ignitionCap();
//    }
//}

color("Yellow") {
    lightCapBody();
}

translate([0,0,-28]) {
    color("Green") {
        lightCapLid();
    }
}


//color("Purple") {
//    translate([0,0,25]) {
//        lowerMiddle();
//    }
//}
//
//color("Red") {
//    translate([0,0,175]) {
//        upperMiddle();
//    }
//}









 





