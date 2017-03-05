use <Threaded/Thread_Library.scad>

$fn=75;

module ignitionCap() {
    difference() {
        union() {
            translate([0,0,-10]) {
                cylinder(h=60, r=20.5);
            }
            translate([0,0,-10]) {
                cylinder(h=40, r=25);
            }
                  
            // lower male threads
            translate([0,0,-23]) {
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

        // top inner-cutout
        translate([0,0,25]) {
            cylinder(h=60, r=18);
        }

        // bottom cutout
        translate([0,0,-28]) {
            cylinder(h=50, r=18);
        }

        // Toggle cut-out
        translate([-6,-6,0]) {
            cylinder(h=30, r=4);
        }
        
        // Switch cut-out
        translate([5,5,0]) {
            cylinder(h=30, r=4);
        }        
    }
}

module spinConnectorHolder() {          

    // slip ring retainer
    difference() {
        // main body
        translate([0,0,-10]) {
            cylinder(h=10, r=20);
        } 
        
        // side cutout large
        translate([5,-20,-10]) {     
            cube([40, 40, 30]);
        }
        
        // outer center cutout
        translate([0,0,-9]) {
            cylinder(h=10, r=6.25);
        }    
 
        // inner center cutout
        translate([0,0,-13]) {
            cylinder(h=10, r=3);
        }  
 
        // side cutout small
        translate([0, -1,-12]) {     
            cube([7, 2, 4]);
        }      
    }     


     // upper
    difference() {

        cylinder(h=20, r=25);
        cylinder(h=22, r=21);            
                    
        // upper female threads
        translate([0,0,5]) {
            trapezoidThread(
                length=18, 		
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

    // lower
    difference() {  

        // lower male threads
        translate([0,0,-12]) {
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
   
        // lower cutout
        translate([0,0,-15]) {
            cylinder(h=25, r=20);
        }  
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
            
            // body
            translate([0,0,-14]) {
                cylinder(h=25, r=25);
            }
            
             // lower male threads
            translate([0,0,-29]) {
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
        
        // body cutout
        translate([0,0,-20]) {
            cylinder(h=50, r=19);
        }        
       
        // cable passthrough
        translate([0,0,-30]) {
            cylinder(h=50, r=13);
        }
        
        // LED cutout
        translate([0,0,-43]) {
            cylinder(h=20, r=24);
        }  
    }
}

module lightCapLid() {
    
    difference() {
        union() {
            difference() {     
          
                // body
                cylinder(h=16, r=32);
        
                 // female threads
                trapezoidThread(
                    length=23, 		
                    pitch=3, 			
                    pitchRadius=29, 	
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
            
            // cable passthrough tube
            cylinder(h=19, r=10); 
        }
        
        // cable passthrough cutout
        translate([0,0,-5]) {
            cylinder(h=30, r=8);
        }  
    }      
}

module mount() {
    
    difference() {
        translate([-28,12,2]) {
            cube([55.5, 20, 129.5]);
        }        
        cylinder(h=140, r=26);
    }    
}


color("Green") {
    translate([0,0,380]) {
        ignitionCap();
    }
}

//color("Red") {
//    translate([0,0,330]) {
//        spinConnectorHolder();
//    }
//}
//
//color("Red") {
//    translate([0,0,175]) {
//        upperMiddle();
//    }
//}
//
//color("Purple") {
//    translate([0,0,25]) {
//        lowerMiddle();
//    }
//}
//
//color("Yellow") {
//    lightCapBody();
//}
//
//translate([0,0,-28]) {
//    color("Green") {
//        lightCapLid();
//    }
//}
//
//color("Red") {
//    translate([50,50,25]) {
//        mount();
//    }    
//}
//








 





