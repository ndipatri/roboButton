use <Threaded/Thread_Library.scad>

$fn=75;

module ignitionCap() {
         
    // beacon side wall
    translate([-9, -19, -40]) {
        rotate([0, 0, -20]) {
            cube([2, 40, 30]);
        }
    }
    
    translate([-19, -10, -10]) {
        rotate([0, 0, -20]) {
            cube([7, 32, 2]);
        }
    }    
    
    difference() {
        union() {
            translate([0,0,-40]) {
                cylinder(h=80, r=20.5);
            }
            translate([0,0,-40]) {
                cylinder(h=70, r=25);
            }
                  
            // lower male threads
            translate([0,0,-53]) {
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
        translate([0,0,-58]) {
            cylinder(h=80, r=18);
        }

        // Toggle cut-out
        translate([2,-9,0]) {
            cylinder(h=30, r=4);
        }
        
        // Switch cut-out
        translate([7,6,0]) {
            cylinder(h=30, r=4);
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

module button_mount() {
    
    difference() {
        translate([-28,12,2]) {
            cube([55.5, 20, 129.5]);
        }        
        cylinder(h=140, r=26);
    }    
}

module compressor_mount() {
    
    difference() {
        translate([-28,12,2]) {
            cube([55.5, 40, 129.5]);
        }        
        cylinder(h=140, r=26);
       
        translate([0,62,2]) {
            scale([1.3,1.4]) {
                cylinder(h=140, r=22);
            }
        } 

        translate([-40,0,20]) {
            cube([100, 100, 180]);
        }


    }    
}

module body_standoff_for_holder() {
    
    difference() {
        translate([-33,-5,2]) {
            cube([65, 90, 30]);
        }        
        cylinder(h=140, r=26);
       
        translate([0, 79, 2]) {
            cylinder(h=140, r=26);
        } 




    }    
}


//
//color("Green") {
//    translate([0,0,380]) {
//        ignitionCap();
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
//        button_mount();
//    }    
//}
color("Red") {
    body_standoff_for_holder();
}










 





