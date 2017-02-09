$fn=52;

module bottom() {
    color("Green") {
        translate([-40, -65, 0]) {
            cube([80, 130, 2]);
        }
    }
} 

module right_wall() {
    difference() {   
        union() {
            // wall
            translate([-40, 63, 2]) {
                color("Red") {
                    cube([80, 2, 40]);
                }
            }
            
            // AC-duct
            translate([-12, 64, 20]) {
                rotate([90,0,0]) {
                    translate([-10, -18, 0]) {
                        cube([20, 15, 12]);
                    }
                }            
            }
        }
        // AC-duct cut-outs
        union() {
            translate([-12,25,0]) {
                translate([0, 42, 20]) {
                    rotate([90,0,0]) {
                        color("Purple") {
                            cylinder(h=25, r=8);
                        }
                    }
                }
                translate([-10, 38, 15]) {
                    rotate([90,0,0]) {
                        color("Yellow") {
                            cube([20, 20, 23]);
                        }
                    }
                }  
                translate([-12, 33, 10]) {
                    rotate([0,90,0]) {
                        color("Green") {
                            cylinder(h=30, r=3);
                        }
                    }
                }   
            }
        }     
    }
}

module left_wall() {
    // wall
    translate([-40, 63, 2]) {
        color("Red") {
            cube([80, 2, 40]);
        }
    }
}

module corner_column() {
    translate([38, 63, 2]) {
        color("Blue") {
            rotate([0, 0, 90]) {
                cylinder(h=40, r=2);
            }
        }
    }
}

module corner_bevel() {
    translate([42, 59, -5]) {
        rotate([0, 0, 45]) {
            cube([5, 20, 152]);
        }
    }
}


module top_bezel_corner() {
    // corner-column
    translate([38, 63, 24]) {
        rotate([0, 0, 90]) {
            cylinder(h=8, r=3);
        }
    }
    
    // edge
    translate([40, 62.5, 24]) {
        rotate([0, 0, 90]) {
            cube([6,80,8]);
        }
    }
    
    // edge
    rotate([0,0,90]) {
        translate([40, -41.5, 24]) {
            rotate([0, 0, 90]) {
                cube([4,160,8]);
            }
        }   
    }
}

//////////////////////////////////////////////////////////////
// START RENDERING
//////////////////////////////////////////////////////////////

module body() {
    difference() {
        union() {
            right_wall();
            mirror([0,1,0]) {
                left_wall();
            }
            // back
            translate([-38, -65, 2]) {
                rotate([0,0,90]) {
                    cube([128, 2, 40]);
                }
            }
            
            // front
            translate([40, -65, 2]) {
                rotate([0,0,90]) {
                    cube([128, 2, 40]);
                }
            }
            bottom();
                        
//            // Bean standoffs
//            difference() {
//                color("Yellow") {
//                    translate([26, -29, 2]) {
//                        cylinder(h=30, r=4);
//                    }
//                    translate([26, 20, 2]) {
//                        cylinder(h=30, r=4);
//                    } 
//                }   
//                
//                color("Orange") {
//                    translate([26, -26, 11]) {
//                        cylinder(h=30, r=1.5);
//                    }
//                    translate([26, 17, 11]) {
//                        cylinder(h=30, r=1.5);
//                    }        
//                }              
//            }
            
            corner_column();
            mirror([0,1,0]) {
                corner_column();
            }
            mirror([1,0,0]) {
                corner_column();
                mirror([0,1,0]) {
                    corner_column();
                }
            }   
        }
        
        // Toggle cut-out
        translate([25, 70, 16]) {
            rotate([90, 90, 0]) {
                cylinder(h=10, r=4);
            }
        }
    
        // Switch cut-out
        translate([10, 70, 16]) {
            rotate([90, 90, 0]) {
                cylinder(h=10, r=4);
            }
        }
        
        corner_bevel();
        mirror([0,1,0]) {
            corner_bevel();
        }
        mirror([1,0,0]) {
            corner_bevel();
            mirror([0,1,0]) {
                corner_bevel();
            }
        }
        
    
    }
}

module mount() {
    color("Green") {
        translate([-27, -65, -50]) {
            difference() {
                cube([55, 130, 27]);
                rotate([90, 0, 0]) {
                    translate([27.5, 0, -140]) {
                        cylinder(h=150, r=24.25);
                    }
                }
            }    
        }
    }
} 

module top() {
    difference() { 
        union() {   
            
            // Bezel so the top fits into the bottom nicely.
            difference() { 
                color("Purple") {
                    translate([-40, -65, 25]) {
                        cube([80, 130, 15]);
                    }
                }            
                                               
                // Lid Recess
                color("Blue") {
                    translate([0, 0, 38]) {
                        cylinder(h=3, r=38);
                    }      
                } 
                
                color("Red") {
                    translate([-36, -57, 17]) {
                        cube([72, 114, 16]);
                    }
                }   
                
                top_bezel_corner();
                mirror([0,1,0]) {
                    top_bezel_corner();
                }
                mirror([1,0,0]) {
                    top_bezel_corner();
                    mirror([0,1,0]) {
                        top_bezel_corner();
                    }
                }   
         
                corner_bevel();
                mirror([0,1,0]) {
                    corner_bevel();
                }
                mirror([1,0,0]) {
                    corner_bevel();
                    mirror([0,1,0]) {
                        corner_bevel();
                    }
                }       
            }           
        }
        
        // Cutout for NeoPixel LED Ring
        color("Green") {
             translate([-36,-4,20]) {
                  cube([72.5, 8, 20]);
             }
        } 

        // NeoPixel Outer Ring
        color("Orange") {
            translate([0, 0, 35]) {
                 cylinder(h=6, r=37);
            }      
        }
        
        // NeoPixel Inner Ring
        color("Orange") {
            translate([0, 0, 32]) {
                 cylinder(h=6, r=10);
            }      
        }
    }  
}

module ledCap() {
    rotate([0,180,0]) {
        translate([0, 0, 2]) {

            // NeoPixel Cap
            difference() {  
                union() {
                     // Lid
                    color("Red") {
                        translate([0, 0, 51]) {
                             cylinder(h=4, r=37.5);
                        }      
                    }   
                    // Outer
                    color("Orange") {
                        translate([0, 0, 49]) {
                             cylinder(h=2, r=36.5);
                        }      
                    }                 
                    
                    // lock pin 1
                    color("Green") {
                        translate([34.5, -3.5, 42]) {
                            rotate([90, 0, 90]) {
                                cube([9, 12, 2]);
                            }
                        }
                    }
                    
                    // lock pin 2
                    color("Green") {
                        translate([-36.5, -3.5, 42]) {
                            rotate([90, 0, 90]) {
                                cube([9, 12, 2]);
                            }
                        }
                    }                    
                }
                
                // lock pin 1 - cutout
                color("Blue") {
                    translate([33, -7, 47]) {
                        rotate([90, 0, 90]) {
                            cube([6, 2, 4]);
                        }
                    }
                }                

                // lock pin 1 - cutout angle
                color("Blue") {
                    translate([33, -7, 45]) {
                        rotate([90, -10, 90]) {
                            cube([6, 2, 5]);
                        }
                    }
                }             
                     
                // lock pin 2 - cutout
                color("Blue") {
                    translate([-37, 1, 47]) {
                        rotate([90, 0, 90]) {
                            cube([5, 2, 5]);
                        }
                    }
                } 
                  
                // lock pin 2 - cutout angle
                color("Blue") {
                    translate([-37, 1, 46]) {
                        rotate([90, 10, 90]) {
                            cube([6, 2, 5]);
                        }
                    }
                }             
                        
                // Inner
                color("Purple") {
                    translate([0, 0, 48.5]) {
                         cylinder(h=5, r=35);
                    }      
                }
            }  
        }
    }
}


body();
//mount();
//top();

//translate([0, 0, -16]) {
//    rotate([0, 180, -6]) {
//        ledCap();
//    }
//}

    



 





