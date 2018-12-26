'use strict';

const functions = require('firebase-functions');

const {
  dialogflow,
  BasicCard,
  Permission,
  Carousel,
  Suggestions,
  Image
} = require('actions-on-google');

const Particle = require('particle-api-js');
const https = require('https');
const querystring = require('querystring');

const app = dialogflow({debug: true});
exports.roboButton = functions.https.onRequest(app);

// The following are intents that help with basic conversational
// issues (welcome, user persistence, no-response, etc.)

// The welcome intent has a follow-up intent.. so we can present Suggestions
app.intent('Default Welcome Intent', (conv) => {
  const name = conv.user.storage.userName;
  if (!name) {
    // Asks the user's permission to know their name, for personalization.
    conv.ask(new Permission({
      context: 'Hi there, to get to know you better',
      permissions: 'NAME',
    }));
  } else {
    return startConversation(conv, name);
  }
 });

// Handle the Dialogflow follow-up intent
app.intent('Default Welcome Intent - custom', (conv, {command}) => {
  return getButtonsState(conv.user.storage.deviceData)
  .then(buttonsState => {
    return new Promise((resolve, reject) => {
      console.log('buttonsState: ', buttonsState);

      var deviceData = conv.user.storage.deviceData

      // regardless of the command, we need the list of available buttons
      var connectedButtonsMsg = ''
      var firstButtonExampleText = null
      for (var index = 0; index<deviceData.body.length; index++) {
        if (deviceData.body[index].connected) {
          var buttonName = deviceData.body[index].name

          buttonName = buttonName.replace('_', ' ');

          if (!firstButtonExampleText) {
            firstButtonExampleText = "'Turn on " + buttonName + "'";  
          }

          connectedButtonsMsg += " '" + buttonName + "' "
        }
      }
      
      // NJD TODO - remove
      connectedButtonsMsg = "button1, button 2"
      if (connectedButtonsMsg) {
        if (command === 'list') {
          if (!conv.screen) {
            var message = "Choose from one of these connected buttons:\n" + connectedButtonsMsg + ".\n"
            message += "You can say things like " + firstButtonExampleText
            resolve(conv.ask(message)); // conversation will continue
          } else {
            // NDJ TODO - pass in each button including current state...
            resolve(conv.ask(`Choose from one of these connected buttons...`, 
                             buttonCarousel()));
          }
        } else if (command === 'control') {
          message = "To control buttons,\n"
          message += "you can say things like " + firstButtonExampleText
          resolve(conv.ask(message)); // conversation will continue
        } else {
          resolve(conv.ask("I don't understand. Pleaase try again!")); // conversation will continue
        }
      } else {
        message = 'Sorry, you have no connected buttons at this time.  Goodbye!'
        resolve(conv.close(message)); // conversation ended
      }
    });
  });
});

// Handle the Dialogflow intent named 'actions_intent_PERMISSION'. If user
// agreed to PERMISSION prompt, then boolean value 'permissionGranted' is true.
app.intent('actions_intent_PERMISSION', (conv, params, permissionGranted) => {
  if (!permissionGranted) {
    conv.ask(`OK, no worries. What would you like to do?`);
    conv.ask(new Suggestions('control button', 'list button'));
  } else {
    conv.user.storage.userName = conv.user.name.display;
    conv.ask(`Thanks, ${conv.user.storage.userName}. What would you like to do?`);
    conv.ask(new Suggestions('control button', 'list button'));
  }
});

// Handle the Dialogflow NO_INPUT intent.
// Triggered when the user doesn't provide input to the Action
app.intent('actions_intent_NO_INPUT', (conv) => {
  // Use the number of reprompts to vary response
  const repromptCount = parseInt(conv.arguments.get('REPROMPT_COUNT'));
  if (repromptCount === 0) {
    conv.ask('Hellooo? Remember? Buttons');
  } else if (repromptCount === 1) {
    conv.ask(`Hellooo? Please say what you want to do with buttons.`);
  } else if (conv.arguments.get('IS_FINAL_REPROMPT')) {
    conv.close(`Sorry we're having trouble. Let's ` +
      `try this again later. Goodbye.`);
  }
});

app.intent('control button', (conv, {button_name, state}) => {
  var optionArg = conv.arguments.get('OPTION')

  if (optionArg) {
    // This intent was triggered with OPTION event
    // <state> <button_name> is OPTION format
    var options = optionArg.split(' ');
    state = options[0]
    button_name = options[1]
  }

  return handleControlButtonIntent(conv, button_name, state)
});

app.catch((conv, e) => {
  console.error(e);
  conv.close("Oops. Something went wrong." + e);
});

function startConversation(conv, name) {
  return getListOfButtons()
  .then(deviceData => {
    return new Promise((resolve, reject) => {
      console.log('Devices: ', deviceData);

      // our devices are now available throughout conversation
      conv.user.storage.deviceData = deviceData;

      conv.ask(`Hi again, ${name}. What would you like to do?`);
      resolve(conv.ask(new Suggestions('control button', 'list buttons')));
    })
  })
}

function handleControlButtonIntent(conv, button_name, state) {
  
  if (!state) {
    // tell the user we don't know how to proceed if there's no ledState parameter
    return new Promise((resolve, reject) => {
       resolve(conv.close("I don't understand"));
    });
  }
  
  if (state !== 'on' && state !== 'off') {
    return new Promise((resolve, reject) => {
      resolve(conv.close(`I don't know how to turn the ${buttonName} ${state}`));
    });
  }
  
  const escapedButtonName = button_name.replace(' ', '_');
  
  var particle = new Particle()

  return particle.login({
      username: 'ndipatri@gmail.com',
      password: '224AS1^C%$^B*8'
    })
    .then(authTokenData => changeButtonState(particle, authTokenData.body.access_token, state, escapedButtonName))
    .then(data => conv.close(button_name + ' has been turned ' + state + '. Goodbye!'))
    .catch(err => conv.close('Action failed!' + err));
}


// NJD TODO - the 'deviceName: name' filter in listDevices doesn't seem to work
// so it returns a list of all buttons.. the [1] is desk light,[0] is disco
// ball.. will need to fix this filter at some point.
//
// The filter only seems to work if you are logged in to a Product and
// not as i've done above as a user... just a guess

// NJD TODO - need to catch any errors from this promise and handle appropriate..
// see https://www.youtube.com/watch?time_continue=92&v=7IkUgCLr5oA @ 5:51
function changeButtonState(particle, token, state, buttonName) {

  return particle.listDevices({
      auth: token,
      deviceName: buttonName
    })
    .then(deviceData => particle.callFunction({
      deviceId: deviceData.body[0].id,
      name: 'updateState',
      argument: '::' + state + '::spst::',
      auth: token
    }));
}

function getButtonsState(connectedDevices) {
  var stateRequests = []

  for (var index = 0; index<connectedDevices.body.length; index++) {
    stateRequests.push(
        particle.getVaraible({
          deviceId: connectedDevices.body[index].id,
          name: 'state',
          auth: token
        })
    );
  }

  return Promise.all(stateRequests);
}

function getListOfButtons() {
  
  particle = new Particle()

  return particle.login({
      username: 'ndipatri@gmail.com',
      password: '224AS1^C%$^B*8'
    })
    .then(token => particle.listDevices({auth: token.body.access_token}))
}

const buttonCarousel = () => {
  const carousel = new Carousel({
    items: {
      'on box_button': {
        title: 'Turn on Box Button',
        synonyms: ['robo', 'button'],
        image: new Image({
          url: 'https://i.stack.imgur.com/cqNy0.jpg',
          alt: 'Box Button',
        }),
      },
      'off desk_lamp': {
        title: 'Turn off Desk Lamp',
        synonyms: ['desk', 'lamp'],
        image: new Image({
          url: 'https://i.stack.imgur.com/cqNy0.jpg',
          alt: 'Desk Lamp',
        }),
      },
      'on kitchen_light': {
        title: 'Turn on Kitchen Overhead',
        synonyms: ['kitchen', 'overhead'],
        image: new Image({
          url: 'https://i.stack.imgur.com/cqNy0.jpg',
          alt: 'Kitchen Overhead',
        }),
      },      
  }});
  return carousel;
};





